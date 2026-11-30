package vn.edu.iuh.fit.tourbooking.util;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import vn.edu.iuh.fit.tourbooking.exception.BusinessRuleException;

import java.util.Locale;

@Component
@RequiredArgsConstructor
// Lấy câu dịch theo ngôn ngữ hiện tại của request, dùng ở tầng service (nơi không có LocaleResolver trực tiếp).
public class MessageHelper {

    // Thư luôn viết bằng tiếng Việt: thư do bộ hẹn giờ gửi không có request nên không có ngôn ngữ để theo.
    public static final Locale EMAIL_LOCALE = Locale.forLanguageTag("vi");

    private final MessageSource messageSource;

    public String get(String key, Object... args) {
        return messageSource.getMessage(key, args, LocaleContextHolder.getLocale());
    }

    // Lấy câu dịch cho thư (tiêu đề, dòng chữ thuần) bằng ngôn ngữ cố định của thư.
    public String email(String key, Object... args) {
        return messageSource.getMessage(key, args, EMAIL_LOCALE);
    }

    public String of(BusinessRuleException e) {
        return get(e.getMessageKey(), e.getArgs());
    }
}
