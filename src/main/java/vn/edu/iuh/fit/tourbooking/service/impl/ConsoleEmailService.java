package vn.edu.iuh.fit.tourbooking.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import vn.edu.iuh.fit.tourbooking.config.AppProperties;
import vn.edu.iuh.fit.tourbooking.dto.view.BalanceNotice;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;
import vn.edu.iuh.fit.tourbooking.service.EmailService;

import java.util.List;

@Service
@ConditionalOnProperty(name = "app.mail.mode", havingValue = "console", matchIfMissing = true)
@RequiredArgsConstructor
@Slf4j
// Bản cài đặt EmailService dùng khi phát triển: chỉ in nội dung thư ra console (mặc định app.mail.mode=console).
public class ConsoleEmailService implements EmailService {

    private final AppProperties appProperties;
    private final BookingEmailRenderer renderer;
    private final WelcomeEmailRenderer welcomeRenderer;
    private final GuaranteeEmailRenderer guaranteeRenderer;
    private final BalanceEmailRenderer balanceRenderer;

    @Override
    public void sendBookingConfirmation(Booking booking) {
        String html = renderer.htmlBody(booking);

        log.info("""

                        ==================== [EMAIL] ====================
                        Từ      : {} <{}>
                        Đến     : {}
                        Tiêu đề : {}
                        -------------------------------------------------
                        {}
                        -------------------------------------------------
                        (Đã dựng xong nội dung HTML, {} ký tự. Đặt app.mail.mode=smtp để gửi thật.)
                        =================================================
                        """,
                appProperties.mail().fromName(), appProperties.mail().from(),
                booking.getCustomerEmail(),
                renderer.subject(booking),
                renderer.plainSummary(booking),
                html.length());
    }

    @Override
    public void sendWelcomeEmail(String fullName, String email) {
        String html = welcomeRenderer.htmlBody(fullName, email);

        log.info("""

                        ==================== [EMAIL] ====================
                        Từ      : {} <{}>
                        Đến     : {}
                        Tiêu đề : {}
                        -------------------------------------------------
                        {}
                        -------------------------------------------------
                        (Đã dựng xong nội dung HTML, {} ký tự. Đặt app.mail.mode=smtp để gửi thật.)
                        =================================================
                        """,
                appProperties.mail().fromName(), appProperties.mail().from(),
                email,
                welcomeRenderer.subject(),
                welcomeRenderer.plainSummary(fullName, email),
                html.length());
    }

    @Override
    public void sendDepartureGuaranteed(Booking booking, TourDeparture departure) {
        logMail(booking.getCustomerEmail(), guaranteeRenderer.guaranteedSubject(booking, departure),
                guaranteeRenderer.guaranteedPlain(booking, departure),
                guaranteeRenderer.guaranteedHtml(booking, departure).length());
    }

    @Override
    public void sendBookingCancelledUnderfilled(Booking booking, TourDeparture departure,
                                                List<TourDeparture> alternatives) {
        logMail(booking.getCustomerEmail(), guaranteeRenderer.underfilledSubject(booking, departure),
                guaranteeRenderer.underfilledPlain(booking, departure, alternatives),
                guaranteeRenderer.underfilledHtml(booking, departure, alternatives).length());
    }

    @Override
    public void sendBalanceReminder(Booking booking, BalanceNotice notice) {
        logMail(booking.getCustomerEmail(), balanceRenderer.reminderSubject(booking),
                balanceRenderer.reminderPlain(booking, notice),
                balanceRenderer.reminderHtml(booking, notice).length());
    }

    @Override
    public void sendBookingBalanceOverdue(Booking booking, BalanceNotice notice) {
        logMail(booking.getCustomerEmail(), balanceRenderer.overdueSubject(booking),
                balanceRenderer.overduePlain(booking, notice),
                balanceRenderer.overdueHtml(booking, notice).length());
    }

    // In một lá thư ra log theo khung chung của chế độ console.
    private void logMail(String to, String subject, String plain, int htmlLength) {
        log.info("""

                        ==================== [EMAIL] ====================
                        Từ      : {} <{}>
                        Đến     : {}
                        Tiêu đề : {}
                        -------------------------------------------------
                        {}
                        -------------------------------------------------
                        (Đã dựng xong nội dung HTML, {} ký tự. Đặt app.mail.mode=smtp để gửi thật.)
                        =================================================
                        """,
                appProperties.mail().fromName(), appProperties.mail().from(),
                to, subject, plain, htmlLength);
    }
}
