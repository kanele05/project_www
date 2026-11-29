package vn.edu.iuh.fit.tourbooking.event;

// Một đơn vừa bị huỷ vì lịch khởi hành không đủ khách tối thiểu; sau commit sẽ gửi thư kèm gợi ý lịch khác.
public record BookingCancelledUnderfilledEvent(String bookingCode, Long departureId) {
}
