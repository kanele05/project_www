package vn.edu.iuh.fit.tourbooking.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.test.context.ActiveProfiles;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.service.impl.BalanceEmailRenderer;
import vn.edu.iuh.fit.tourbooking.service.impl.WelcomeEmailRenderer;

import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"GEMINI_API_KEY=", "AI_ENABLED="})
@ActiveProfiles({"dev", "h2"})
// Thư luôn bằng tiếng Việt, kể cả khi ngôn ngữ hiện tại là tiếng Anh hoặc không có request (thư của bộ hẹn giờ).
class EmailLanguageTest {

    @Autowired
    private WelcomeEmailRenderer welcome;
    @Autowired
    private BalanceEmailRenderer balance;

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void emails_are_vietnamese_even_when_current_locale_is_english() {
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        Booking booking = new Booking();
        booking.setCode("TBTEST1");

        assertThat(welcome.subject()).contains("Chào mừng").doesNotContain("Welcome");
        assertThat(welcome.htmlBody("Nguyễn Văn An", "an@example.com")).contains("Xin chào Nguyễn Văn An").doesNotContain("Hello");
        assertThat(balance.reminderSubject(booking)).contains("Nhắc trả phần còn lại").contains("TBTEST1");
        assertThat(balance.overdueSubject(booking)).contains("TBTEST1").doesNotContainIgnoringCase("overdue");
    }
}
