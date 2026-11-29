package vn.edu.iuh.fit.tourbooking.dto.view;

import java.math.BigDecimal;
import java.time.LocalDate;

// Phương án thanh toán của giỏ ở trang checkout: có cho đặt cọc không, số tiền cọc, phần còn lại, hạn trả (theo tổng chưa trừ mã giảm giá).
public record PaymentPlanView(boolean depositAvailable, int depositPercent, int minDays, BigDecimal total,
                              BigDecimal depositAmount, BigDecimal balanceAmount, LocalDate balanceDueDate,
                              LocalDate earliestDeparture, String unavailableReason) {
}
