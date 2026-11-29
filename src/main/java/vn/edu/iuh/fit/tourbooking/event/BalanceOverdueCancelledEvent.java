package vn.edu.iuh.fit.tourbooking.event;

// Một đơn vừa bị huỷ vì quá hạn trả phần còn lại (giữ cọc); sau commit sẽ gửi thư báo.
public record BalanceOverdueCancelledEvent(String bookingCode) {
}
