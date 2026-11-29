package vn.edu.iuh.fit.tourbooking.service.impl;

import lombok.RequiredArgsConstructor;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import vn.edu.iuh.fit.tourbooking.dto.view.BalanceNotice;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.util.MessageHelper;

import java.time.format.DateTimeFormatter;

@Component
@RequiredArgsConstructor
// Dựng tiêu đề, HTML (Thymeleaf) và bản tóm tắt văn bản của hai thư hạn thanh toán: nhắc trả phần còn lại, huỷ do quá hạn.
public class BalanceEmailRenderer {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SpringTemplateEngine templateEngine;
    private final MessageHelper messages;

    public String reminderSubject(Booking booking) {
        return messages.get("email.balanceReminder.subject", booking.getCode());
    }

    public String reminderHtml(Booking booking, BalanceNotice notice) {
        return render("email/balance-reminder", booking, notice);
    }

    public String reminderPlain(Booking booking, BalanceNotice notice) {
        return "Mã đơn   : " + booking.getCode() + " - NHẮC TRẢ PHẦN CÒN LẠI\n"
                + "Cần trả  : " + notice.balanceAmount() + " đ, hạn " + notice.dueDate().format(DATE_FORMAT) + "\n"
                + "Lưu ý    : quá hạn đơn sẽ bị huỷ và mất khoản cọc " + notice.keptDeposit() + " đ";
    }

    public String overdueSubject(Booking booking) {
        return messages.get("email.balanceOverdue.subject", booking.getCode());
    }

    public String overdueHtml(Booking booking, BalanceNotice notice) {
        return render("email/booking-balance-overdue", booking, notice);
    }

    public String overduePlain(Booking booking, BalanceNotice notice) {
        return "Mã đơn   : " + booking.getCode() + " - ĐÃ HUỶ (quá hạn trả phần còn lại)\n"
                + "Hạn trả  : " + notice.dueDate().format(DATE_FORMAT) + ", còn thiếu " + notice.balanceAmount() + " đ\n"
                + "Khoản cọc " + notice.keptDeposit() + " đ được giữ làm phí huỷ";
    }

    private String render(String template, Booking booking, BalanceNotice notice) {
        Context context = new Context(LocaleContextHolder.getLocale());
        context.setVariable("booking", booking);
        context.setVariable("notice", notice);
        return templateEngine.process(template, context);
    }
}
