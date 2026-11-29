package vn.edu.iuh.fit.tourbooking.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.edu.iuh.fit.tourbooking.dto.view.BalanceNotice;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.event.BalanceOverdueCancelledEvent;
import vn.edu.iuh.fit.tourbooking.event.BalanceReminderEvent;

@Component
@RequiredArgsConstructor
@Slf4j
// Gửi thư hạn trả phần còn lại sau khi giao dịch commit: thư nhắc và thư huỷ do quá hạn (giữ cọc); lỗi gửi chỉ ghi log.
public class BalanceEmailListener {

    private final BookingService bookingService;
    private final PaymentService paymentService;
    private final EmailService emailService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onReminder(BalanceReminderEvent event) {
        try {
            Booking booking = bookingService.getDetailByCode(event.bookingCode());
            BalanceNotice notice = paymentService.reminderNoticeOf(booking.getId());
            if (notice != null) {
                emailService.sendBalanceReminder(booking, notice);
            }
        } catch (RuntimeException e) {
            log.error("Không gửi được thư nhắc phần còn lại cho đơn {}: {}", event.bookingCode(), e.getMessage(), e);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onOverdueCancelled(BalanceOverdueCancelledEvent event) {
        try {
            Booking booking = bookingService.getDetailByCode(event.bookingCode());
            BalanceNotice notice = paymentService.overdueNoticeOf(booking.getId());
            if (notice != null) {
                emailService.sendBookingBalanceOverdue(booking, notice);
            }
        } catch (RuntimeException e) {
            log.error("Không gửi được thư huỷ quá hạn cho đơn {}: {}", event.bookingCode(), e.getMessage(), e);
        }
    }
}
