package vn.edu.iuh.fit.tourbooking.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import vn.edu.iuh.fit.tourbooking.repository.BookingRepository;

import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
// Bộ hẹn giờ chốt gom khách (mục 16.2.4): đóng lịch GATHERING quá hạn rồi huỷ từng đơn trong giao dịch riêng; chạy lại an toàn.
public class GuaranteeDeadlineScheduler {

    private final DepartureGuaranteeService guaranteeService;
    private final BookingService bookingService;
    private final BookingRepository bookingRepository;

    public record RunResult(int departuresClosed, int bookingsCancelled, int failed) {
    }

    // Chạy định kỳ; cố ý KHÔNG @Transactional để mỗi lời gọi sang bean khác tự mở giao dịch riêng (gotcha #64).
    @Scheduled(fixedDelay = 15, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void scheduledRun() {
        try {
            runNow();
        } catch (RuntimeException e) {
            log.error("Bộ hẹn giờ chốt gom khách lỗi: {}", e.getMessage(), e);
        }
    }

    // Logic dùng chung cho bộ hẹn giờ và nút "Chạy kiểm tra hạn chốt ngay": giao dịch 1 đóng lịch, giao dịch riêng cho từng đơn.
    public RunResult runNow() {
        int closed = 0;
        int cancelled = 0;
        int failed = 0;

        for (Long id : guaranteeService.findOverdueGatheringIds()) {
            try {
                if (guaranteeService.markUnderfilled(id)) {
                    closed++;
                }
            } catch (RuntimeException e) {
                failed++;
                log.error("Không đóng được lịch khởi hành id={} thiếu khách: {}", id, e.getMessage(), e);
            }
        }

        List<String> codes = bookingRepository.findOpenCodesOnUnderfilledDepartures();
        for (String code : codes) {
            try {
                if (bookingService.cancelForUnderfilled(code)) {
                    cancelled++;
                }
            } catch (RuntimeException e) {
                failed++;
                log.error("Không huỷ được đơn {} do thiếu khách: {}", code, e.getMessage(), e);
            }
        }

        if (closed > 0 || cancelled > 0 || failed > 0) {
            log.info("Bộ hẹn giờ mục 16.2.4: đóng {} lịch, huỷ {} đơn, {} lỗi", closed, cancelled, failed);
        }
        return new RunResult(closed, cancelled, failed);
    }
}
