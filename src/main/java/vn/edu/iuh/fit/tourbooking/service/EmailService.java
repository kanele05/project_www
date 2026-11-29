package vn.edu.iuh.fit.tourbooking.service;

import vn.edu.iuh.fit.tourbooking.dto.view.BalanceNotice;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;

import java.util.List;

// Gửi thư xác nhận đặt tour và thư chào mừng đăng ký; có hai cách cài đặt (console/SMTP).
public interface EmailService {

    void sendBookingConfirmation(Booking booking);

    void sendWelcomeEmail(String fullName, String email);

    // Thư "tour chắc chắn khởi hành" cho một đơn của lịch vừa đủ khách.
    void sendDepartureGuaranteed(Booking booking, TourDeparture departure);

    // Thư báo đơn bị huỷ do lịch không đủ khách, kèm gợi ý các lịch khác còn đặt được của cùng tour.
    void sendBookingCancelledUnderfilled(Booking booking, TourDeparture departure, List<TourDeparture> alternatives);

    // Thư nhắc trả phần còn lại trước hạn, nêu rõ quá hạn sẽ mất khoản cọc.
    void sendBalanceReminder(Booking booking, BalanceNotice notice);

    // Thư báo đơn bị huỷ do quá hạn trả phần còn lại và khoản cọc bị giữ.
    void sendBookingBalanceOverdue(Booking booking, BalanceNotice notice);
}
