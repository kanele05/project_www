package vn.edu.iuh.fit.tourbooking.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.edu.iuh.fit.tourbooking.dto.view.GuaranteeView;
import vn.edu.iuh.fit.tourbooking.event.DepartureSeatsChangedEvent;
import vn.edu.iuh.fit.tourbooking.exception.RateLimitExceededException;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

@Service
@Slf4j
// Giữ các kết nối SSE theo lịch khởi hành và đẩy tiến độ gom khách mới tới chúng sau mỗi lần commit làm đổi số chỗ.
public class GuaranteeStreamService {

    static final long TIMEOUT_MS = 30 * 60 * 1000L;
    static final int MAX_PER_DEPARTURE = 200;
    static final int MAX_TOTAL = 2000;
    static final String EVENT_NAME = "guarantee";

    private final DepartureGuaranteeService guaranteeService;
    private final Executor pushExecutor;
    private final ExecutorService ownedExecutor;
    private final Map<Long, List<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final AtomicInteger total = new AtomicInteger();

    @Autowired
    // Bản chạy thật: đẩy tin bằng một luồng nền riêng để một khách chậm không làm kẹt giao dịch vừa commit.
    public GuaranteeStreamService(DepartureGuaranteeService guaranteeService) {
        this.guaranteeService = guaranteeService;
        this.ownedExecutor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "guarantee-sse");
            t.setDaemon(true);
            return t;
        });
        this.pushExecutor = ownedExecutor;
    }

    // Bản cho kiểm thử: chọn bộ thực thi (thường chạy đồng bộ).
    GuaranteeStreamService(DepartureGuaranteeService guaranteeService, Executor pushExecutor) {
        this.guaranteeService = guaranteeService;
        this.pushExecutor = pushExecutor;
        this.ownedExecutor = null;
    }

    // Đăng ký một kết nối mới cho lịch và gửi ngay bản tiến độ hiện tại; 404 nếu lịch không tồn tại, 429 nếu quá giới hạn.
    public SseEmitter subscribe(Long departureId) {
        GuaranteeView first = guaranteeService.view(departureId);
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        if (!register(departureId, emitter)) {
            throw new RateLimitExceededException("error.stream.tooMany");
        }
        if (!send(emitter, first)) {
            remove(departureId, emitter);
        }
        return emitter;
    }

    // Thêm emitter vào sổ (thread-safe), tự gỡ khi hoàn tất/hết hạn/lỗi; false nếu vượt giới hạn.
    boolean register(Long departureId, SseEmitter emitter) {
        if (total.get() >= MAX_TOTAL) {
            return false;
        }
        List<SseEmitter> list = emitters.computeIfAbsent(departureId, k -> new CopyOnWriteArrayList<>());
        synchronized (list) {
            if (list.size() >= MAX_PER_DEPARTURE) {
                return false;
            }
            list.add(emitter);
            total.incrementAndGet();
        }
        Runnable cleanup = () -> remove(departureId, emitter);
        emitter.onCompletion(cleanup);
        emitter.onTimeout(emitter::complete);
        emitter.onError(e -> cleanup.run());
        return true;
    }

    // Gỡ một emitter khỏi sổ (gọi lại nhiều lần vẫn an toàn).
    void remove(Long departureId, SseEmitter emitter) {
        List<SseEmitter> list = emitters.get(departureId);
        if (list != null && list.remove(emitter)) {
            total.decrementAndGet();
        }
    }

    // Số kết nối đang giữ cho một lịch (dùng cho kiểm thử/giám sát).
    public int connections(Long departureId) {
        List<SseEmitter> list = emitters.get(departureId);
        return list == null ? 0 : list.size();
    }

    // Sau commit: nếu lịch có người đang xem thì đẩy tiến độ mới cho họ bằng luồng nền.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onSeatsChanged(DepartureSeatsChangedEvent event) {
        Long id = event.departureId();
        if (connections(id) == 0) {
            return;
        }
        pushExecutor.execute(() -> push(id));
    }

    // Dựng tiến độ mới của lịch và gửi cho mọi kết nối của nó.
    void push(Long departureId) {
        List<SseEmitter> list = emitters.get(departureId);
        if (list == null || list.isEmpty()) {
            return;
        }
        GuaranteeView view;
        try {
            view = guaranteeService.view(departureId);
        } catch (RuntimeException e) {
            log.warn("Không dựng được tiến độ gom khách của lịch {}: {}", departureId, e.getMessage());
            return;
        }
        for (SseEmitter emitter : List.copyOf(list)) {
            if (!send(emitter, view)) {
                remove(departureId, emitter);
            }
        }
    }

    // Gửi dòng chú thích SSE định kỳ để proxy/trình duyệt không cắt kết nối rỗng.
    @Scheduled(fixedRate = 20_000, initialDelay = 20_000)
    public void heartbeat() {
        emitters.forEach((id, list) -> {
            for (SseEmitter emitter : List.copyOf(list)) {
                try {
                    emitter.send(SseEmitter.event().comment("keep-alive"));
                } catch (IOException | RuntimeException e) {
                    complete(emitter, e);
                    remove(id, emitter);
                }
            }
        });
    }

    // Gửi một sự kiện "guarantee"; false nếu kết nối đã hỏng.
    private boolean send(SseEmitter emitter, GuaranteeView view) {
        try {
            emitter.send(SseEmitter.event().name(EVENT_NAME).data(view, MediaType.APPLICATION_JSON));
            return true;
        } catch (IOException | RuntimeException e) {
            complete(emitter, e);
            return false;
        }
    }

    // Đóng emitter hỏng, nuốt mọi lỗi phát sinh khi đóng.
    private void complete(SseEmitter emitter, Exception cause) {
        try {
            emitter.completeWithError(cause);
        } catch (RuntimeException ignored) {
            // đã đóng rồi
        }
    }

    @PreDestroy
    // Tắt luồng nền khi ứng dụng dừng.
    void shutdown() {
        if (ownedExecutor != null) {
            ownedExecutor.shutdownNow();
        }
    }
}
