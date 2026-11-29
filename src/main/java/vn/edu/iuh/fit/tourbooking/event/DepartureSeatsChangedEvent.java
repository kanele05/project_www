package vn.edu.iuh.fit.tourbooking.event;

// Phát mỗi khi số chỗ hoặc trạng thái gom khách của một lịch khởi hành đổi; nghe sau commit để đẩy tiến độ tới trình duyệt.
public record DepartureSeatsChangedEvent(Long departureId) {
}
