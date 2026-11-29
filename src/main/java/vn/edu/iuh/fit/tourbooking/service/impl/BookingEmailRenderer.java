package vn.edu.iuh.fit.tourbooking.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.Payment;
import vn.edu.iuh.fit.tourbooking.entity.PaymentKind;
import vn.edu.iuh.fit.tourbooking.entity.PaymentStatus;
import vn.edu.iuh.fit.tourbooking.service.PaymentService;
import vn.edu.iuh.fit.tourbooking.util.MessageHelper;

import java.util.List;

@Component
@RequiredArgsConstructor
// Dựng tiêu đề, nội dung HTML (qua Thymeleaf) và bản tóm tắt văn bản của thư xác nhận đặt tour.
public class BookingEmailRenderer {

    private final SpringTemplateEngine templateEngine;
    private final MessageHelper messages;
    private final PaymentService paymentService;

    // Lịch thanh toán của đơn đặt cọc (cọc + phần còn lại còn hiệu lực); đơn trả đủ trả danh sách rỗng.
    private List<Payment> schedule(Booking booking) {
        if (!booking.isDepositOrder()) {
            return List.of();
        }
        return paymentService.findByBookingId(booking.getId()).stream()
                .filter(p -> p.getKind() != PaymentKind.FULL && p.getKind() != PaymentKind.REFUND
                        && p.getStatus() != PaymentStatus.FAILED)
                .toList();
    }

    public String subject(Booking booking) {
        return messages.get("email.booking.subject", booking.getCode());
    }

    public String htmlBody(Booking booking) {
        Context context = new Context(LocaleContextHolder.getLocale());
        context.setVariable("booking", booking);
        context.setVariable("schedule", schedule(booking));
        return templateEngine.process("email/booking-confirmation", context);
    }

    // Ghép các dòng chi tiết đơn thành một đoạn văn bản thuần để ghi log/gửi thư dạng chữ.
    public String plainSummary(Booking booking) {
        StringBuilder sb = new StringBuilder();
        sb.append("Mã đơn      : ").append(booking.getCode()).append('\n');
        sb.append("Khách hàng  : ").append(booking.getCustomerName())
                .append(" <").append(booking.getCustomerEmail()).append(">\n");
        sb.append("Điện thoại  : ").append(booking.getCustomerPhone()).append('\n');

        sb.append("Trạng thái  : ").append(messages.get(booking.getStatus().getMessageKey())).append('\n');
        booking.getDetails().forEach(d ->
                sb.append("  - ").append(d.getTourNameSnapshot())
                        .append(" | khởi hành ").append(d.getDeparture().getDepartureDate())
                        .append(" | ").append(d.getNumAdults()).append(" người lớn, ")
                        .append(d.getNumChildren()).append(" trẻ em")
                        .append(" | ").append(d.getSubtotal()).append(" đ\n"));
        sb.append("Tổng cộng   : ").append(booking.getTotalAmount()).append(" đ");
        schedule(booking).forEach(p -> sb.append("\n  + ").append(p.getKind().getDisplayName()).append(": ")
                .append(p.getAmount()).append(" đ")
                .append(p.getDueDate() == null ? "" : " - hạn " + p.getDueDate()));
        return sb.toString();
    }
}
