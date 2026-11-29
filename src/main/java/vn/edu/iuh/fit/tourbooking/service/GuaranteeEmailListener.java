package vn.edu.iuh.fit.tourbooking.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;
import vn.edu.iuh.fit.tourbooking.event.BookingCancelledUnderfilledEvent;
import vn.edu.iuh.fit.tourbooking.event.DepartureGuaranteedEvent;
import vn.edu.iuh.fit.tourbooking.repository.BookingRepository;

import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
// Gửi thư gom khách sau khi giao dịch commit: "chắc chắn khởi hành" cho mọi đơn chưa huỷ, "huỷ do thiếu khách" kèm lịch gợi ý.
public class GuaranteeEmailListener {

    private static final int MAX_ALTERNATIVES = 5;

    private final BookingService bookingService;
    private final BookingRepository bookingRepository;
    private final DepartureGuaranteeService guaranteeService;
    private final EmailService emailService;

    // Lịch vừa chắc chắn khởi hành: mỗi đơn chưa huỷ một thư; lỗi gửi một đơn không cản các đơn còn lại.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onGuaranteed(DepartureGuaranteedEvent event) {
        List<String> codes = bookingRepository.findNotCancelledCodesByDepartureId(event.departureId());
        for (String code : codes) {
            try {
                Booking booking = bookingService.getDetailByCode(code);
                TourDeparture departure = departureOf(booking, event.departureId());
                if (departure != null) {
                    emailService.sendDepartureGuaranteed(booking, departure);
                }
            } catch (RuntimeException e) {
                log.error("Không gửi được thư chắc chắn khởi hành cho đơn {}: {}", code, e.getMessage(), e);
            }
        }
    }

    // Đơn vừa bị huỷ do thiếu khách: thư báo kèm các lịch khác còn đặt được của cùng tour.
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCancelledUnderfilled(BookingCancelledUnderfilledEvent event) {
        try {
            Booking booking = bookingService.getDetailByCode(event.bookingCode());
            TourDeparture departure = departureOf(booking, event.departureId());
            if (departure == null) {
                return;
            }
            List<TourDeparture> alternatives = guaranteeService.findAlternatives(
                    departure.getTour().getId(), departure.getId(), MAX_ALTERNATIVES);
            emailService.sendBookingCancelledUnderfilled(booking, departure, alternatives);
        } catch (RuntimeException e) {
            log.error("Không gửi được thư huỷ do thiếu khách cho đơn {}: {}",
                    event.bookingCode(), e.getMessage(), e);
        }
    }

    private TourDeparture departureOf(Booking booking, Long departureId) {
        return booking.getDetails().stream()
                .map(d -> d.getDeparture())
                .filter(d -> d.getId().equals(departureId))
                .findFirst()
                .orElse(null);
    }
}
