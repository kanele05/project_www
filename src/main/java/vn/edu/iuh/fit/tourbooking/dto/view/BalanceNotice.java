package vn.edu.iuh.fit.tourbooking.dto.view;

import java.math.BigDecimal;
import java.time.LocalDate;

// Nội dung thư nhắc/huỷ quá hạn phần còn lại: số phải trả, hạn, khoản cọc đã thu (bị giữ nếu quá hạn) và có đúng hôm nay là hạn không.
public record BalanceNotice(BigDecimal balanceAmount, LocalDate dueDate, BigDecimal keptDeposit, boolean dueToday) {
}
