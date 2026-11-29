package vn.edu.iuh.fit.tourbooking.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
// Lúc khởi động cảnh báo (không chặn) nếu các mốc ngày không đúng thứ tự: hạn chót đặt < hạn trả phần còn lại < hạn chốt gom khách.
public class BookingConfigChecker {

    private final AppProperties appProperties;

    @PostConstruct
    void check() {
        AppProperties.Booking cfg = appProperties.booking();
        if (!(cfg.cutoffDays() < cfg.balanceDueDaysBefore() && cfg.balanceDueDaysBefore() < cfg.guaranteeDaysBefore())) {
            log.warn("Cấu hình mốc ngày lệch thứ tự: cần cutoffDays ({}) < balanceDueDaysBefore ({}) < guaranteeDaysBefore ({})",
                    cfg.cutoffDays(), cfg.balanceDueDaysBefore(), cfg.guaranteeDaysBefore());
        }
    }
}
