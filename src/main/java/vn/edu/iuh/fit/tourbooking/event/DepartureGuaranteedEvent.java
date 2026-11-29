package vn.edu.iuh.fit.tourbooking.event;

// Một lịch khởi hành vừa chuyển sang CHẮC CHẮN KHỞI HÀNH; sau commit sẽ gửi thư cho mọi đơn chưa huỷ.
public record DepartureGuaranteedEvent(Long departureId) {
}
