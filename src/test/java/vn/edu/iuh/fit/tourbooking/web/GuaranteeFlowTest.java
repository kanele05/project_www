package vn.edu.iuh.fit.tourbooking.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.iuh.fit.tourbooking.dto.form.CheckoutForm;
import vn.edu.iuh.fit.tourbooking.dto.form.DepartureForm;
import vn.edu.iuh.fit.tourbooking.dto.form.PassengerForm;
import vn.edu.iuh.fit.tourbooking.dto.form.PassengerGroupForm;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.BookingStatus;
import vn.edu.iuh.fit.tourbooking.entity.BookingStatusHistory;
import vn.edu.iuh.fit.tourbooking.entity.GuaranteeStatus;
import vn.edu.iuh.fit.tourbooking.entity.Payment;
import vn.edu.iuh.fit.tourbooking.entity.PaymentStatus;
import vn.edu.iuh.fit.tourbooking.entity.Tour;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;
import vn.edu.iuh.fit.tourbooking.entity.User;
import vn.edu.iuh.fit.tourbooking.event.BookingCancelledUnderfilledEvent;
import vn.edu.iuh.fit.tourbooking.event.DepartureGuaranteedEvent;
import vn.edu.iuh.fit.tourbooking.event.DepartureSeatsChangedEvent;
import vn.edu.iuh.fit.tourbooking.exception.BusinessRuleException;
import vn.edu.iuh.fit.tourbooking.repository.BookingRepository;
import vn.edu.iuh.fit.tourbooking.repository.BookingStatusHistoryRepository;
import vn.edu.iuh.fit.tourbooking.repository.TourDepartureRepository;
import vn.edu.iuh.fit.tourbooking.repository.TourRepository;
import vn.edu.iuh.fit.tourbooking.repository.UserRepository;
import vn.edu.iuh.fit.tourbooking.security.CustomUserDetails;
import vn.edu.iuh.fit.tourbooking.service.BookingService;
import vn.edu.iuh.fit.tourbooking.service.CartService;
import vn.edu.iuh.fit.tourbooking.service.DepartureGuaranteeService;
import vn.edu.iuh.fit.tourbooking.service.DepartureService;
import vn.edu.iuh.fit.tourbooking.service.GuaranteeDeadlineScheduler;
import vn.edu.iuh.fit.tourbooking.service.PaymentService;
import vn.edu.iuh.fit.tourbooking.session.Cart;
import vn.edu.iuh.fit.tourbooking.session.CartItem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Luồng "tour chắc chắn khởi hành" (SPEC mục 16) chạy trên ứng dụng thật + H2: chốt theo ngưỡng, giữ chốt, tới hạn thiếu thì huỷ + hoàn tiền, chặn đặt/trộn giỏ, khoá ngưỡng.
@SpringBootTest(properties = {"GEMINI_API_KEY=", "AI_ENABLED="})
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "h2"})
@RecordApplicationEvents
class GuaranteeFlowTest {

    private static final AtomicInteger OFFSET = new AtomicInteger(400);

    @Autowired MockMvc mvc;
    @Autowired ApplicationEvents events;
    @Autowired TourRepository tours;
    @Autowired TourDepartureRepository departures;
    @Autowired BookingRepository bookings;
    @Autowired BookingStatusHistoryRepository histories;
    @Autowired UserRepository users;
    @Autowired BookingService bookingService;
    @Autowired CartService cartService;
    @Autowired PaymentService paymentService;
    @Autowired DepartureService departureService;
    @Autowired DepartureGuaranteeService guaranteeService;
    @Autowired GuaranteeDeadlineScheduler scheduler;

    private TourDeparture newDeparture(int seats, Integer min) {
        return newDeparture(1L, seats, min);
    }

    // Lịch mới ở xa (tránh trùng ngày), có hoặc không có ngưỡng.
    private TourDeparture newDeparture(Long tourId, int seats, Integer min) {
        Tour tour = tours.findById(tourId).orElseThrow();
        LocalDate go = LocalDate.now().plusDays(OFFSET.incrementAndGet());
        TourDeparture d = new TourDeparture(tour, go, go.plusDays(2), seats,
                new BigDecimal("1000000"), new BigDecimal("500000"));
        d.setMinParticipants(min);
        d.setGuaranteeStatus(min == null ? null : GuaranteeStatus.GATHERING);
        return departures.save(d);
    }

    private TourDeparture reload(Long id) {
        return departures.findWithTourById(id).orElseThrow();
    }

    private User customer(String email) {
        return users.findByEmail(email).orElseThrow();
    }

    private Cart cartOf(TourDeparture d, int adults, int children) {
        Cart cart = new Cart();
        cart.addOrMerge(new CartItem(reload(d.getId()), adults, children));
        return cart;
    }

    private CheckoutForm formFor(Cart cart) {
        CheckoutForm form = new CheckoutForm();
        form.setCustomerName("Khách thử nghiệm");
        form.setCustomerEmail("thu.nghiem@example.com");
        form.setCustomerPhone("0900000001");
        form.setPaymentMethod("Chuyển khoản ngân hàng");
        for (CartItem item : cart.getItems()) {
            PassengerGroupForm group = new PassengerGroupForm();
            group.setDepartureId(item.getDepartureId());
            for (int i = 0; i < item.getNumAdults(); i++) {
                PassengerForm p = new PassengerForm();
                p.setFullName("Người lớn " + i);
                group.getAdults().add(p);
            }
            for (int i = 0; i < item.getNumChildren(); i++) {
                PassengerForm p = new PassengerForm();
                p.setFullName("Trẻ em " + i);
                group.getChildren().add(p);
            }
            form.getPassengerGroups().add(group);
        }
        return form;
    }

    private Booking order(String email, TourDeparture d, int adults, int children) {
        Cart cart = cartOf(d, adults, children);
        return bookingService.placeOrder(customer(email).getId(), formFor(cart), cart);
    }

    private void pay(Booking booking) {
        Payment pending = paymentService.findByBookingId(booking.getId()).stream()
                .filter(p -> p.getStatus() == PaymentStatus.PENDING).findFirst().orElseThrow();
        paymentService.markPaid(pending.getId(), booking.getCode(), "TXN-" + booking.getCode());
    }

    @Test
    void reaching_the_threshold_guarantees_the_departure_and_keeps_it_after_a_cancellation() {
        TourDeparture d = newDeparture(10, 3);

        Booking first = order("khanglehoang2602@gmail.com", d, 2, 0);
        assertThat(reload(d.getId()).getGuaranteeStatus()).isEqualTo(GuaranteeStatus.GATHERING);
        assertThat(reload(d.getId()).getBookedSeats()).isEqualTo(2);

        Booking second = order("khanglehoang2602+binh@gmail.com", d, 1, 0);
        TourDeparture after = reload(d.getId());
        assertThat(after.getGuaranteeStatus()).isEqualTo(GuaranteeStatus.GUARANTEED);
        assertThat(events.stream(DepartureGuaranteedEvent.class))
                .anyMatch(e -> e.departureId().equals(d.getId()));
        assertThat(events.stream(DepartureSeatsChangedEvent.class))
                .anyMatch(e -> e.departureId().equals(d.getId()));

        // Đã chốt thì huỷ bớt đơn vẫn giữ nguyên trạng thái, chỗ được trả.
        bookingService.updateStatus(first.getCode(), BookingStatus.CANCELLED, null, "thử");
        TourDeparture kept = reload(d.getId());
        assertThat(kept.getGuaranteeStatus()).isEqualTo(GuaranteeStatus.GUARANTEED);
        assertThat(kept.getBookedSeats()).isEqualTo(1);
        assertThat(bookings.findByCode(second.getCode()).orElseThrow().getStatus()).isEqualTo(BookingStatus.PENDING);
    }

    @Test
    void past_the_deadline_with_too_few_guests_cancels_and_refunds_and_a_second_run_is_harmless() {
        TourDeparture d = newDeparture(3L, 10, 5);
        Booking paid = order("khanglehoang2602@gmail.com", d, 2, 0);
        pay(paid);
        Booking unpaid = order("khanglehoang2602+binh@gmail.com", d, 1, 0);
        BigDecimal paidAmount = bookings.findByCode(paid.getCode()).orElseThrow().getTotalAmount();

        // Chưa tới hạn chốt: chạy kiểm tra không đụng gì tới lịch này.
        scheduler.runNow();
        assertThat(reload(d.getId()).getGuaranteeStatus()).isEqualTo(GuaranteeStatus.GATHERING);

        // Dời ngày đi vào trong tầm hạn chốt (ngày đi - 5 < hôm nay) để mô phỏng thời gian trôi qua.
        TourDeparture moved = reload(d.getId());
        moved.setDepartureDate(LocalDate.now().plusDays(3));
        moved.setReturnDate(LocalDate.now().plusDays(5));
        departures.save(moved);

        GuaranteeDeadlineScheduler.RunResult first = scheduler.runNow();
        assertThat(first.departuresClosed()).isGreaterThanOrEqualTo(1);
        assertThat(first.bookingsCancelled()).isGreaterThanOrEqualTo(2);
        assertThat(first.failed()).isZero();

        TourDeparture closed = reload(d.getId());
        assertThat(closed.getGuaranteeStatus()).isEqualTo(GuaranteeStatus.UNDERFILLED);
        assertThat(closed.isActive()).isFalse();
        assertThat(closed.getAvailableSeats()).isEqualTo(closed.getTotalSeats());

        for (Booking b : List.of(paid, unpaid)) {
            assertThat(bookings.findByCode(b.getCode()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CANCELLED);
            List<BookingStatusHistory> history = histories.findByBookingCode(b.getCode());
            BookingStatusHistory last = history.get(history.size() - 1);
            assertThat(last.getToStatus()).isEqualTo(BookingStatus.CANCELLED);
            assertThat(last.getChangedBy()).isNull();
            assertThat(last.getReason()).isEqualTo(BookingService.UNDERFILLED_REASON);
        }
        List<Payment> payments = paymentService.findByBookingId(paid.getId());
        Payment refund = payments.stream().filter(p -> p.getStatus() == PaymentStatus.REFUNDED).findFirst().orElseThrow();
        assertThat(refund.getAmount()).isEqualByComparingTo(paidAmount);
        assertThat(paymentService.findByBookingId(unpaid.getId()))
                .noneMatch(p -> p.getStatus() == PaymentStatus.REFUNDED || p.getStatus() == PaymentStatus.PENDING);
        assertThat(events.stream(BookingCancelledUnderfilledEvent.class))
                .extracting(BookingCancelledUnderfilledEvent::bookingCode)
                .contains(paid.getCode(), unpaid.getCode());

        // Chạy lần hai: không lỗi, không huỷ thêm, không hoàn tiền thêm.
        GuaranteeDeadlineScheduler.RunResult second = scheduler.runNow();
        assertThat(second.failed()).isZero();
        assertThat(second.bookingsCancelled()).isZero();
        assertThat(paymentService.findByBookingId(paid.getId()).stream()
                .filter(p -> p.getStatus() == PaymentStatus.REFUNDED).count()).isEqualTo(1);
    }

    @Test
    void leftover_open_bookings_on_an_underfilled_departure_are_swept_up() {
        TourDeparture d = newDeparture(10, 5);
        Booking b = order("cuong.le@gmail.com", d, 1, 0);

        TourDeparture forced = reload(d.getId());
        forced.setGuaranteeStatus(GuaranteeStatus.UNDERFILLED);
        forced.setActive(false);
        departures.save(forced);

        GuaranteeDeadlineScheduler.RunResult result = scheduler.runNow();
        assertThat(result.bookingsCancelled()).isGreaterThanOrEqualTo(1);
        assertThat(bookings.findByCode(b.getCode()).orElseThrow().getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(reload(d.getId()).getAvailableSeats()).isEqualTo(10);
    }

    @Test
    void a_gathering_departure_past_its_deadline_accepts_no_new_booking() {
        TourDeparture d = newDeparture(4L, 10, 5);
        TourDeparture late = reload(d.getId());
        late.setDepartureDate(LocalDate.now().plusDays(3));
        late.setReturnDate(LocalDate.now().plusDays(5));
        departures.save(late);

        // Bộ hẹn giờ thật có thể đã kịp đóng lịch này (UNDERFILLED) - vẫn là bị chặn, chỉ khác câu báo.
        List<String> blocked = List.of("error.guarantee.deadlinePassed", "error.guarantee.underfilled");
        assertThatThrownBy(() -> order("khanglehoang2602@gmail.com", d, 1, 0))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(blocked).contains(e.getMessageKey()));
        assertThatThrownBy(() -> cartService.addByDeparture(new MockHttpSession(), d.getId(), 1, 0))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(blocked.contains(e.getMessageKey()) || e.getMessageKey().equals("error.cart.notBookable")).isTrue());
        assertThat(reload(d.getId()).getBookedSeats()).isZero();
        assertThat(guaranteeService.view(d.getId()).bookable()).isFalse();
    }

    @Test
    void a_departure_with_a_threshold_must_be_its_own_order() {
        TourDeparture gathering = newDeparture(10, 4);
        TourDeparture plain = newDeparture(2L, 10, null);

        MockHttpSession gatheringFirst = new MockHttpSession();
        cartService.addByDeparture(gatheringFirst, gathering.getId(), 1, 0);
        cartService.addByDeparture(gatheringFirst, gathering.getId(), 1, 0);
        assertThat(cartService.getCart(gatheringFirst).getItemCount()).isEqualTo(1);
        assertThatThrownBy(() -> cartService.addByDeparture(gatheringFirst, plain.getId(), 1, 0))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.guarantee.cartMixed.existing"));

        MockHttpSession plainFirst = new MockHttpSession();
        cartService.addByDeparture(plainFirst, plain.getId(), 1, 0);
        assertThatThrownBy(() -> cartService.addByDeparture(plainFirst, gathering.getId(), 1, 0))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.guarantee.cartMixed.adding"));

        // placeOrder kiểm lại dù giỏ được dựng thẳng, bỏ qua CartService.
        Cart mixed = new Cart();
        mixed.addOrMerge(new CartItem(reload(gathering.getId()), 1, 0));
        mixed.addOrMerge(new CartItem(reload(plain.getId()), 1, 0));
        Long userId = customer("khanglehoang2602@gmail.com").getId();
        assertThatThrownBy(() -> bookingService.placeOrder(userId, formFor(mixed), mixed))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.guarantee.cartMixed.order"));
        assertThat(reload(gathering.getId()).getBookedSeats()).isZero();
        assertThat(reload(plain.getId()).getBookedSeats()).isZero();
    }

    @Test
    void admin_threshold_rules_lock_once_settled_and_lowering_to_the_booked_count_guarantees_at_once() {
        TourDeparture d = newDeparture(10, 5);
        order("khanglehoang2602@gmail.com", d, 2, 0);

        DepartureForm form = DepartureForm.from(reload(d.getId()));
        form.setMinParticipants(11);
        assertThatThrownBy(() -> departureService.save(1L, form))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.guarantee.minRange"));

        form.setMinParticipants(2);
        departureService.save(1L, form);
        assertThat(reload(d.getId()).getGuaranteeStatus()).isEqualTo(GuaranteeStatus.GUARANTEED);

        DepartureForm raise = DepartureForm.from(reload(d.getId()));
        raise.setMinParticipants(8);
        assertThatThrownBy(() -> departureService.save(1L, raise))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.guarantee.thresholdLocked"));
        assertThat(reload(d.getId()).getMinParticipants()).isEqualTo(2);

        // Bỏ ngưỡng ở lịch đang GATHERING thì lịch chạy như cũ.
        TourDeparture other = newDeparture(10, 5);
        DepartureForm clear = DepartureForm.from(reload(other.getId()));
        clear.setMinParticipants(null);
        departureService.save(1L, clear);
        TourDeparture cleared = reload(other.getId());
        assertThat(cleared.getMinParticipants()).isNull();
        assertThat(cleared.getGuaranteeStatus()).isNull();

        // Chốt sớm chỉ áp cho lịch đang GATHERING.
        TourDeparture early = newDeparture(10, 5);
        guaranteeService.guaranteeNow(1L, early.getId());
        assertThat(reload(early.getId()).getGuaranteeStatus()).isEqualTo(GuaranteeStatus.GUARANTEED);
        assertThatThrownBy(() -> guaranteeService.guaranteeNow(1L, early.getId()))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.guarantee.notGathering"));
    }

    @Test
    void public_json_endpoint_and_admin_pages_expose_the_gathering_progress() throws Exception {
        TourDeparture d = newDeparture(10, 4);
        order("khanglehoang2602@gmail.com", d, 3, 0);

        mvc.perform(get("/api/departures/{id}/guarantee", d.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departureId").value(d.getId()))
                .andExpect(jsonPath("$.minParticipants").value(4))
                .andExpect(jsonPath("$.bookedSeats").value(3))
                .andExpect(jsonPath("$.remaining").value(1))
                .andExpect(jsonPath("$.status").value("GATHERING"))
                .andExpect(jsonPath("$.deadlineText").isNotEmpty());
        mvc.perform(get("/api/departures/{id}/guarantee", 987654321L)).andExpect(status().isNotFound());

        mvc.perform(get("/api/tours/1/departures"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + d.getId() + ")].guaranteeStatus").value("GATHERING"))
                .andExpect(jsonPath("$[?(@.id == " + d.getId() + ")].minParticipants").value(4))
                .andExpect(jsonPath("$[?(@.id == " + d.getId() + ")].bookedSeats").value(3));

        User admin = customer("admin@tourbooking.vn");
        String page = mvc.perform(get("/admin/tours/1/departures").with(user(new CustomUserDetails(admin))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("</html>").contains("3/4").contains("minParticipants");

        // Lịch GATHERING còn ≤ 3 ngày tới hạn chốt mà thiếu khách hiện trên bảng điều khiển.
        TourDeparture risky = newDeparture(6L, 10, 6);
        TourDeparture near = reload(risky.getId());
        near.setDepartureDate(LocalDate.now().plusDays(7));
        near.setReturnDate(LocalDate.now().plusDays(9));
        departures.save(near);
        String dashboard = mvc.perform(get("/admin").with(user(new CustomUserDetails(admin))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(dashboard).contains("</html>").contains("atRiskDepartures").contains("0/6");

        mvc.perform(post("/admin/guarantee/run-check").with(csrf()).with(user(new CustomUserDetails(admin))))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/admin/tours/6/departures/{id}/guarantee-now", risky.getId())
                        .with(csrf()).with(user(new CustomUserDetails(admin))))
                .andExpect(status().is3xxRedirection());
        assertThat(reload(risky.getId()).getGuaranteeStatus()).isEqualTo(GuaranteeStatus.GUARANTEED);
    }
}
