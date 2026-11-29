package vn.edu.iuh.fit.tourbooking.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

// Gom các cấu hình riêng của ứng dụng (application.properties, tiền tố "app.") thành một record kiểu mạnh.
@ConfigurationProperties(prefix = "app")
public record AppProperties(Upload upload, Mail mail, Booking booking) {

    public record Upload(String dir, String urlPrefix) {
    }

    public record Mail(String mode, String from, String fromName) {
    }

    public record Booking(int cutoffDays, int pendingExpiryHours, int selfCancelMinDays,
                          int fullRefundMinDays, int partialRefundPercent,
                          @DefaultValue("5") int guaranteeDaysBefore,
                          @DefaultValue("30") int depositPercent,
                          @DefaultValue("10") int depositMinDays,
                          @DefaultValue("3") int balanceDueDaysBefore,
                          @DefaultValue("2") int balanceReminderDaysBefore) {
    }
}
