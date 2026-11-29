package vn.edu.iuh.fit.tourbooking.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.fit.tourbooking.config.AppProperties;
import vn.edu.iuh.fit.tourbooking.dto.view.GuaranteeView;
import vn.edu.iuh.fit.tourbooking.entity.GuaranteeStatus;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;
import vn.edu.iuh.fit.tourbooking.event.DepartureGuaranteedEvent;
import vn.edu.iuh.fit.tourbooking.event.DepartureSeatsChangedEvent;
import vn.edu.iuh.fit.tourbooking.exception.BusinessRuleException;
import vn.edu.iuh.fit.tourbooking.exception.ResourceNotFoundException;
import vn.edu.iuh.fit.tourbooking.repository.TourDepartureRepository;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Slf4j
// Quy tắc "tour chắc chắn khởi hành" (SPEC mục 16.2): đánh giá chốt, chốt sớm, đặt ngưỡng, đóng lịch thiếu khách, chặn đặt/trộn giỏ.
public class DepartureGuaranteeService {

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final TourDepartureRepository departureRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AppProperties appProperties;

    public record AtRiskDeparture(Long departureId, Long tourId, String tourName, LocalDate departureDate,
                                  LocalDate deadline, long daysLeft, int bookedSeats,
                                  int minParticipants, int missing) {
    }

    private int daysBefore() {
        return appProperties.booking().guaranteeDaysBefore();
    }

    // Đủ ngưỡng thì chuyển GATHERING -> GUARANTEED (gọi trong giao dịch đã khoá dòng lịch); trả true nếu vừa chốt.
    public boolean evaluate(TourDeparture departure) {
        if (departure.getGuaranteeStatus() != GuaranteeStatus.GATHERING
                || departure.getMinParticipants() == null
                || departure.getBookedSeats() < departure.getMinParticipants()) {
            return false;
        }
        departure.setGuaranteeStatus(GuaranteeStatus.GUARANTEED);
        log.info("Lịch khởi hành {} đủ ngưỡng ({}/{} khách): CHẮC CHẮN KHỞI HÀNH",
                departure.getId(), departure.getBookedSeats(), departure.getMinParticipants());
        eventPublisher.publishEvent(new DepartureGuaranteedEvent(departure.getId()));
        eventPublisher.publishEvent(new DepartureSeatsChangedEvent(departure.getId()));
        return true;
    }

    // Chặn đặt vào lịch đã huỷ do thiếu khách hoặc lịch đang gom khách đã qua hạn chốt (mục 16.2.5).
    public void requireAcceptingBookings(TourDeparture departure) {
        if (departure.isGuaranteeOpen(daysBefore())) {
            return;
        }
        String tourName = departure.getTour().getName();
        if (departure.getGuaranteeStatus() == GuaranteeStatus.UNDERFILLED) {
            throw new BusinessRuleException("error.guarantee.underfilled",
                    tourName, departure.getDepartureDate().format(DATE_FORMAT));
        }
        throw new BusinessRuleException("error.guarantee.deadlinePassed",
                tourName, departure.guaranteeDeadline(daysBefore()).format(DATE_FORMAT));
    }

    // Lịch có ngưỡng phải đặt thành đơn riêng: kiểm lịch định thêm so với các lịch khác đang có trong giỏ (mục 16.2.6).
    public void requireSeparateOrder(TourDeparture departure, Collection<Long> otherDepartureIds) {
        if (otherDepartureIds.isEmpty()) {
            return;
        }
        if (departure.hasThreshold()) {
            throw new BusinessRuleException("error.guarantee.cartMixed.adding", departure.getTour().getName());
        }
        boolean cartHasThreshold = departureRepository.findAllById(otherDepartureIds).stream()
                .anyMatch(TourDeparture::hasThreshold);
        if (cartHasThreshold) {
            throw new BusinessRuleException("error.guarantee.cartMixed.existing");
        }
    }

    // Kiểm lại ở bước đặt đơn: đơn có nhiều dòng thì không dòng nào được thuộc lịch có ngưỡng.
    public void requireSeparateOrder(Collection<TourDeparture> departuresInOrder) {
        if (departuresInOrder.size() > 1 && departuresInOrder.stream().anyMatch(TourDeparture::hasThreshold)) {
            throw new BusinessRuleException("error.guarantee.cartMixed.order");
        }
    }

    // Admin đặt/bỏ/đổi ngưỡng (gọi trong giao dịch đã khoá dòng lịch): chỉ khi chưa có ngưỡng hoặc đang GATHERING, hạ xuống tới số đã đặt thì chốt ngay.
    public void applyThreshold(TourDeparture departure, Integer newMin) {
        GuaranteeStatus status = departure.getGuaranteeStatus();
        boolean changed = !Objects.equals(newMin, departure.getMinParticipants());

        if (status != null && status.isLocked()) {
            if (changed) {
                throw new BusinessRuleException("error.guarantee.thresholdLocked",
                        departure.getBookedSeats());
            }
            return;
        }
        if (newMin == null) {
            departure.setMinParticipants(null);
            departure.setGuaranteeStatus(null);
            return;
        }
        if (newMin < 1 || newMin > departure.getTotalSeats()) {
            throw new BusinessRuleException("error.guarantee.minRange", departure.getTotalSeats());
        }
        departure.setMinParticipants(newMin);
        departure.setGuaranteeStatus(GuaranteeStatus.GATHERING);

        if (evaluate(departure)) {
            return;
        }
        if (changed && departure.isGatheringPastDeadline(daysBefore())) {
            throw new BusinessRuleException("error.guarantee.thresholdAfterDeadline",
                    departure.guaranteeDeadline(daysBefore()).format(DATE_FORMAT));
        }
    }

    // Nút "Chốt đoàn sớm": GATHERING -> GUARANTEED theo ý admin dù chưa đủ ngưỡng.
    @Transactional
    public void guaranteeNow(Long tourId, Long departureId) {
        TourDeparture departure = lockOfTour(tourId, departureId);
        if (departure.getGuaranteeStatus() != GuaranteeStatus.GATHERING) {
            throw new BusinessRuleException("error.guarantee.notGathering");
        }
        departure.setGuaranteeStatus(GuaranteeStatus.GUARANTEED);
        log.info("Admin chốt đoàn sớm lịch khởi hành {} ({}/{} khách)",
                departureId, departure.getBookedSeats(), departure.getMinParticipants());
        eventPublisher.publishEvent(new DepartureGuaranteedEvent(departureId));
        eventPublisher.publishEvent(new DepartureSeatsChangedEvent(departureId));
    }

    // Giao dịch 1 của việc đóng lịch thiếu khách: GATHERING -> UNDERFILLED và active=false; chạy lại trên lịch đã xử lý thì bỏ qua (trả false).
    @Transactional
    public boolean markUnderfilled(Long departureId) {
        TourDeparture departure = departureRepository.findByIdForUpdate(departureId).orElse(null);
        if (departure == null || departure.getGuaranteeStatus() != GuaranteeStatus.GATHERING) {
            return false;
        }
        if (evaluate(departure) || !departure.isGatheringPastDeadline(daysBefore())) {
            return false;
        }
        departure.setGuaranteeStatus(GuaranteeStatus.UNDERFILLED);
        departure.setActive(false);
        log.info("Lịch khởi hành {} qua hạn chốt mà chỉ có {}/{} khách: UNDERFILLED, ngừng bán",
                departureId, departure.getBookedSeats(), departure.getMinParticipants());
        eventPublisher.publishEvent(new DepartureSeatsChangedEvent(departureId));
        return true;
    }

    // Id các lịch GATHERING đã qua hạn chốt (ngày đi sớm hơn hôm nay + số ngày chốt).
    @Transactional(readOnly = true)
    public List<Long> findOverdueGatheringIds() {
        return departureRepository.findGatheringIdsUpTo(LocalDate.now().plusDays(daysBefore() - 1L));
    }

    // Lịch GATHERING còn không quá withinDays ngày tới hạn chốt (kể cả đã quá hạn chờ xử lý) mà vẫn thiếu khách.
    @Transactional(readOnly = true)
    public List<AtRiskDeparture> findAtRisk(int withinDays) {
        LocalDate today = LocalDate.now();
        return departureRepository.findGatheringWithTourUpTo(today.plusDays(daysBefore() + (long) withinDays))
                .stream()
                .filter(d -> d.getMinParticipants() != null && d.getBookedSeats() < d.getMinParticipants())
                .map(d -> {
                    LocalDate deadline = d.guaranteeDeadline(daysBefore());
                    return new AtRiskDeparture(d.getId(), d.getTour().getId(), d.getTour().getName(),
                            d.getDepartureDate(), deadline, ChronoUnit.DAYS.between(today, deadline),
                            d.getBookedSeats(), d.getMinParticipants(),
                            d.getMinParticipants() - d.getBookedSeats());
                })
                .toList();
    }

    // Các lịch khác của cùng tour còn đặt được (còn chỗ, còn mở bán, chưa quá hạn chốt) - gợi ý trong thư huỷ do thiếu khách.
    @Transactional(readOnly = true)
    public List<TourDeparture> findAlternatives(Long tourId, Long excludeDepartureId, int limit) {
        int days = daysBefore();
        return departureRepository.findOtherOpen(tourId, excludeDepartureId,
                        LocalDate.now().plusDays(appProperties.booking().cutoffDays())).stream()
                .filter(d -> d.isGuaranteeOpen(days))
                .limit(limit)
                .toList();
    }

    // Tiến độ gom khách của một lịch (cho API JSON và SSE); 404 nếu không có lịch.
    @Transactional(readOnly = true)
    public GuaranteeView view(Long departureId) {
        TourDeparture departure = departureRepository.findWithTourById(departureId)
                .orElseThrow(() -> ResourceNotFoundException.of("lịch khởi hành", departureId));
        return toView(departure);
    }

    // Dựng GuaranteeView từ một lịch đã nạp kèm tour.
    public GuaranteeView toView(TourDeparture d) {
        int days = daysBefore();
        int booked = d.getBookedSeats();
        Integer min = d.getMinParticipants();
        LocalDate deadline = d.hasThreshold() ? d.guaranteeDeadline(days) : null;
        long daysToDeadline = deadline == null ? 0 : ChronoUnit.DAYS.between(LocalDate.now(), deadline);
        boolean passed = deadline != null && LocalDate.now().isAfter(deadline);
        int percent = min == null ? 0 : Math.min(100, booked * 100 / min);
        boolean bookable = d.isBookable(appProperties.booking().cutoffDays()) && d.isGuaranteeOpen(days);
        return new GuaranteeView(d.getId(), d.getTour().getId(), d.hasThreshold(), min,
                d.getTotalSeats(), booked, min == null ? 0 : Math.max(0, min - booked), percent,
                d.getGuaranteeStatus(), deadline, deadline == null ? null : deadline.format(DATE_FORMAT),
                daysToDeadline, passed, bookable);
    }

    // Khoá bi quan lịch và kiểm đúng thuộc tour.
    private TourDeparture lockOfTour(Long tourId, Long departureId) {
        TourDeparture departure = departureRepository.findByIdForUpdate(departureId)
                .orElseThrow(() -> ResourceNotFoundException.of("lịch khởi hành", departureId));
        if (!departure.getTour().getId().equals(tourId)) {
            throw ResourceNotFoundException.of("lịch khởi hành", departureId);
        }
        return departure;
    }
}
