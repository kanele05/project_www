package vn.edu.iuh.fit.tourbooking.event;

// Một đơn vừa được ghi nhận cần nhắc trả phần còn lại; sau commit sẽ gửi thư nhắc.
public record BalanceReminderEvent(String bookingCode) {
}
