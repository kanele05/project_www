package vn.edu.iuh.fit.tourbooking.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
// Bộ hẹn giờ hạn trả phần còn lại (SPEC mục 17.4): huỷ đơn quá hạn (giữ cọc) và gửi thư nhắc, mỗi đơn một giao dịch riêng; chạy lại an toàn.
public class BalanceDueScheduler {

    private final PaymentService paymentService;
    private final BookingService bookingService;

    // Công tắc tự chạy: app.scheduler.auto-run=false (biến SCHEDULER_AUTO_RUN) thì chỉ chạy khi admin bấm nút, dùng khi demo.
    @Value("${app.scheduler.auto-run:true}")
    private boolean autoRun;

    // Nhắc trong log lúc khởi động nếu đang tắt tự chạy, để khỏi quên bật lại.
    @PostConstruct
    void logAutoRun() {
        if (!autoRun) {
            log.warn("Bộ hẹn giờ hạn thanh toán KHÔNG tự chạy (app.scheduler.auto-run=false): chỉ chạy khi bấm nút ở trang quản trị.");
        }
    }

    public record RunResult(int cancelled, int reminded, int failed) {
    }

    // Chạy định kỳ; cố ý KHÔNG @Transactional để mỗi lời gọi sang bean khác tự mở giao dịch riêng (gotcha #64).
    @Scheduled(fixedDelay = 15, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void scheduledRun() {
        if (!autoRun) {
            return;
        }
        try {
            runNow();
        } catch (RuntimeException e) {
            log.error("Bộ hẹn giờ hạn thanh toán lỗi: {}", e.getMessage(), e);
        }
    }

    // Logic dùng chung cho bộ hẹn giờ và nút "Chạy kiểm tra hạn thanh toán ngay": huỷ đơn quá hạn trước, rồi nhắc đơn tới ngày nhắc.
    public RunResult runNow() {
        int cancelled = 0;
        int reminded = 0;
        int failed = 0;

        for (String code : paymentService.findOverdueBalanceBookingCodes()) {
            try {
                if (bookingService.cancelForBalanceOverdue(code)) {
                    cancelled++;
                }
            } catch (RuntimeException e) {
                failed++;
                log.error("Không huỷ được đơn {} quá hạn phần còn lại: {}", code, e.getMessage(), e);
            }
        }

        for (Long paymentId : paymentService.findBalanceReminderIds()) {
            try {
                if (paymentService.markReminded(paymentId)) {
                    reminded++;
                }
            } catch (RuntimeException e) {
                failed++;
                log.error("Không nhắc được khoản thanh toán {}: {}", paymentId, e.getMessage(), e);
            }
        }

        if (cancelled > 0 || reminded > 0 || failed > 0) {
            log.info("Bộ hẹn giờ mục 17.4: huỷ {} đơn quá hạn, nhắc {} đơn, {} lỗi", cancelled, reminded, failed);
        }
        return new RunResult(cancelled, reminded, failed);
    }
}
