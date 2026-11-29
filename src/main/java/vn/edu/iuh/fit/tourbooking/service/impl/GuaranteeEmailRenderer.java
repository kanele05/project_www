package vn.edu.iuh.fit.tourbooking.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import vn.edu.iuh.fit.tourbooking.dto.view.BalanceNotice;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;
import vn.edu.iuh.fit.tourbooking.service.PaymentService;
import vn.edu.iuh.fit.tourbooking.util.MessageHelper;

import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
@RequiredArgsConstructor
// Dựng tiêu đề, HTML (Thymeleaf) và bản tóm tắt văn bản của hai thư gom khách: chắc chắn khởi hành, huỷ do thiếu khách.
public class GuaranteeEmailRenderer {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SpringTemplateEngine templateEngine;
    private final MessageHelper messages;
    private final PaymentService paymentService;

    public String guaranteedSubject(Booking booking, TourDeparture departure) {
        return messages.get("email.guaranteed.subject", departure.getTour().getName(),
                departure.getDepartureDate().format(DATE_FORMAT));
    }

    public String guaranteedHtml(Booking booking, TourDeparture departure) {
        Context context = new Context(LocaleContextHolder.getLocale());
        context.setVariable("booking", booking);
        context.setVariable("departure", departure);
        context.setVariable("balance", paymentService.reminderNoticeOf(booking.getId()));
        return templateEngine.process("email/departure-guaranteed", context);
    }

    public String guaranteedPlain(Booking booking, TourDeparture departure) {
        BalanceNotice balance = paymentService.reminderNoticeOf(booking.getId());
        return "Mã đơn   : " + booking.getCode() + "\n"
                + "Tour     : " + departure.getTour().getName() + "\n"
                + "Khởi hành: " + departure.getDepartureDate().format(DATE_FORMAT) + " - CHẮC CHẮN KHỞI HÀNH"
                + (balance == null ? "" : "\nCòn lại  : " + balance.balanceAmount() + " đ, hạn trả "
                + balance.dueDate().format(DATE_FORMAT));
    }

    public String underfilledSubject(Booking booking, TourDeparture departure) {
        return messages.get("email.underfilled.subject", booking.getCode());
    }

    public String underfilledHtml(Booking booking, TourDeparture departure, List<TourDeparture> alternatives) {
        Context context = new Context(LocaleContextHolder.getLocale());
        context.setVariable("booking", booking);
        context.setVariable("departure", departure);
        context.setVariable("alternatives", alternatives);
        return templateEngine.process("email/booking-underfilled", context);
    }

    public String underfilledPlain(Booking booking, TourDeparture departure, List<TourDeparture> alternatives) {
        StringBuilder sb = new StringBuilder();
        sb.append("Mã đơn   : ").append(booking.getCode()).append(" - ĐÃ HUỶ (không đủ số khách tối thiểu)\n");
        sb.append("Tour     : ").append(departure.getTour().getName()).append('\n');
        sb.append("Khởi hành: ").append(departure.getDepartureDate().format(DATE_FORMAT)).append('\n');
        if (alternatives.isEmpty()) {
            sb.append("Gợi ý    : (hiện chưa có lịch khởi hành khác còn đặt được)");
        } else {
            sb.append("Gợi ý lịch khác:");
            alternatives.forEach(a -> sb.append("\n  - ").append(a.getDepartureDate().format(DATE_FORMAT))
                    .append(" (còn ").append(a.getAvailableSeats()).append(" chỗ)"));
        }
        return sb.toString();
    }
}
