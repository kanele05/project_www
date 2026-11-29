package vn.edu.iuh.fit.tourbooking.dto.view;

import vn.edu.iuh.fit.tourbooking.entity.PaymentState;

import java.math.BigDecimal;
import java.time.LocalDate;

// Tình trạng thanh toán của một đơn kèm số liệu hiển thị: đã thu, còn phải thu và hạn trả phần còn lại (balanceDueDate null nếu không còn).
public record PaymentSummary(PaymentState state, BigDecimal totalAmount, BigDecimal paidTotal,
                             BigDecimal balanceDue, LocalDate balanceDueDate, boolean depositOrder,
                             BigDecimal depositAmount, int percentPaid) {
}
