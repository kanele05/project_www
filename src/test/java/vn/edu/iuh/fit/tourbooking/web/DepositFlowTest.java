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
import vn.edu.iuh.fit.tourbooking.dto.form.PassengerForm;
import vn.edu.iuh.fit.tourbooking.dto.form.PassengerGroupForm;
import vn.edu.iuh.fit.tourbooking.dto.view.PaymentSummary;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.BookingStatus;
import vn.edu.iuh.fit.tourbooking.entity.BookingStatusHistory;
import vn.edu.iuh.fit.tourbooking.entity.GuaranteeStatus;
import vn.edu.iuh.fit.tourbooking.entity.Payment;
import vn.edu.iuh.fit.tourbooking.entity.PaymentKind;
import vn.edu.iuh.fit.tourbooking.entity.PaymentState;
import vn.edu.iuh.fit.tourbooking.entity.PaymentStatus;
import vn.edu.iuh.fit.tourbooking.entity.Tour;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;
import vn.edu.iuh.fit.tourbooking.entity.User;
import vn.edu.iuh.fit.tourbooking.event.BalanceOverdueCancelledEvent;
import vn.edu.iuh.fit.tourbooking.event.BalanceReminderEvent;
import vn.edu.iuh.fit.tourbooking.exception.BusinessRuleException;
import vn.edu.iuh.fit.tourbooking.repository.BookingRepository;
import vn.edu.iuh.fit.tourbooking.repository.BookingStatusHistoryRepository;
import vn.edu.iuh.fit.tourbooking.repository.PaymentRepository;
import vn.edu.iuh.fit.tourbooking.repository.TourDepartureRepository;
import vn.edu.iuh.fit.tourbooking.repository.TourRepository;
import vn.edu.iuh.fit.tourbooking.repository.UserRepository;
import vn.edu.iuh.fit.tourbooking.security.CustomUserDetails;
import vn.edu.iuh.fit.tourbooking.service.BalanceDueScheduler;
import vn.edu.iuh.fit.tourbooking.service.BookingExpiryScheduler;
import vn.edu.iuh.fit.tourbooking.service.BookingService;
import vn.edu.iuh.fit.tourbooking.service.CartService;
import vn.edu.iuh.fit.tourbooking.service.GuaranteeDeadlineScheduler;
import vn.edu.iuh.fit.tourbooking.service.PaymentService;
import vn.edu.iuh.fit.tourbooking.session.Cart;
import vn.edu.iuh.fit.tourbooking.session.CartItem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Luồng đặt cọc (SPEC mục 17) trên ứng dụng thật + H2: cọc làm tròn, chặn điều kiện, thu theo thứ tự, hoàn thành, quá hạn giữ cọc, nhắc hạn, hoàn khi huỷ, sửa số khách sau cọc.
@SpringBootTest(properties = {"GEMINI_API_KEY=", "AI_ENABLED="})
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "h2"})
@RecordApplicationEvents
class DepositFlowTest {

    private static final AtomicInteger FAR = new AtomicInteger(800);
    private static final AtomicInteger TOUR = new AtomicInteger(9);

    @Autowired MockMvc mvc;
    @Autowired ApplicationEvents events;
    @Autowired TourRepository tours;
    @Autowired TourDepartureRepository departures;
    @Autowired BookingRepository bookings;
    @Autowired PaymentRepository paymentRepository;
    @Autowired BookingStatusHistoryRepository histories;
    @Autowired UserRepository users;
    @Autowired BookingService bookingService;
    @Autowired CartService cartService;
    @Autowired PaymentService paymentService;
    @Autowired BalanceDueScheduler balanceScheduler;
    @Autowired BookingExpiryScheduler expiryScheduler;
    @Autowired GuaranteeDeadlineScheduler guaranteeScheduler;

    // Mỗi lịch dùng một tour riêng (tour 10..19) để không đụng ràng buộc (tour, ngày).
    private TourDeparture newDeparture(int daysAhead, Integer min, String adultPrice) {
        long tourId = 10 + (TOUR.incrementAndGet() % 10);
        Tour tour = tours.findById(tourId).orElseThrow();
        LocalDate go = LocalDate.now().plusDays(daysAhead);
        TourDeparture d = new TourDeparture(tour, go, go.plusDays(2), 20,
                new BigDecimal(adultPrice), new BigDecimal("500000"));
        d.setMinParticipants(min);
        d.setGuaranteeStatus(min == null ? null : GuaranteeStatus.GATHERING);
        return departures.save(d);
    }

    // Lịch ở xa, tự tăng ngày để mỗi lịch một ngày riêng trên cùng tour.
    private TourDeparture farDeparture(Integer min) {
        return farDeparture(min, "1000000");
    }

    private TourDeparture farDeparture(Integer min, String adultPrice) {
        long tourId = 10 + (TOUR.incrementAndGet() % 10);
        Tour tour = tours.findById(tourId).orElseThrow();
        LocalDate go = LocalDate.now().plusDays(FAR.incrementAndGet());
        TourDeparture d = new TourDeparture(tour, go, go.plusDays(2), 20,
                new BigDecimal(adultPrice), new BigDecimal("500000"));
        d.setMinParticipants(min);
        d.setGuaranteeStatus(min == null ? null : GuaranteeStatus.GATHERING);
        return departures.save(d);
    }

    private TourDeparture reload(Long id) {
        return departures.findWithTourById(id).orElseThrow();
    }

    private void moveDeparture(Long id, int daysAhead) {
        TourDeparture d = reload(id);
        d.setDepartureDate(LocalDate.now().plusDays(daysAhead));
        d.setReturnDate(LocalDate.now().plusDays(daysAhead + 2L));
        departures.save(d);
    }

    private User customer(String email) {
        return users.findByEmail(email).orElseThrow();
    }

    private CheckoutForm formFor(Cart cart, String plan, boolean agree) {
        CheckoutForm form = new CheckoutForm();
        form.setCustomerName("Khách thử nghiệm");
        form.setCustomerEmail("thu.nghiem@example.com");
        form.setCustomerPhone("0900000001");
        form.setPaymentMethod("Chuyển khoản ngân hàng");
        form.setPaymentPlan(plan);
        form.setAgreeDepositTerms(agree);
        for (CartItem item : cart.getItems()) {
            PassengerGroupForm group = new PassengerGroupForm();
            group.setDepartureId(item.getDepartureId());
            for (int i = 0; i < item.getNumAdults(); i++) {
                PassengerForm p = new PassengerForm();
                p.setFullName("Người lớn " + i);
                group.getAdults().add(p);
            }
            form.getPassengerGroups().add(group);
        }
        return form;
    }

    private Booking order(TourDeparture d, int adults, String plan, boolean agree) {
        Cart cart = new Cart();
        cart.addOrMerge(new CartItem(reload(d.getId()), adults, 0));
        return bookingService.placeOrder(customer("khanglehoang2602@gmail.com").getId(), formFor(cart, plan, agree), cart);
    }

    private Booking deposit(TourDeparture d, int adults) {
        return order(d, adults, CheckoutForm.PLAN_DEPOSIT, true);
    }

    private Booking fresh(Booking b) {
        return bookings.findByCode(b.getCode()).orElseThrow();
    }

    private List<Payment> pays(Booking b) {
        return paymentService.findByBookingId(b.getId());
    }

    private Payment of(Booking b, PaymentKind kind) {
        return pays(b).stream().filter(p -> p.getKind() == kind).reduce((first, second) -> second).orElseThrow();
    }

    private void markPaid(Booking b, PaymentKind kind) {
        Payment p = pays(b).stream()
                .filter(x -> x.getKind() == kind && x.getStatus() == PaymentStatus.PENDING)
                .findFirst().orElseThrow();
        paymentService.markPaid(p.getId(), b.getCode(), "TXN-" + p.getId());
    }

    private void setDue(Booking b, LocalDate due) {
        Payment balance = of(b, PaymentKind.BALANCE);
        balance.setDueDate(due);
        paymentRepository.save(balance);
    }

    @Test
    void the_deposit_is_rounded_to_the_nearest_thousand_and_the_rest_becomes_the_balance() {
        TourDeparture d = farDeparture(null, "1234567");
        Booking b = deposit(d, 2);

        assertThat(fresh(b).getTotalAmount()).isEqualByComparingTo("2469134");
        assertThat(fresh(b).getDepositPercent()).isEqualTo(30);
        Payment depositRow = of(b, PaymentKind.DEPOSIT);
        Payment balanceRow = of(b, PaymentKind.BALANCE);
        assertThat(depositRow.getAmount()).isEqualByComparingTo("741000");
        assertThat(balanceRow.getAmount()).isEqualByComparingTo("1728134");
        assertThat(balanceRow.getDueDate()).isEqualTo(d.getDepartureDate().minusDays(3));
        assertThat(pays(b)).allMatch(p -> p.getStatus() == PaymentStatus.PENDING);
        assertThat(paymentService.stateOf(fresh(b))).isEqualTo(PaymentState.UNPAID);

        // Trả đủ một lần: một khoản FULL, không có mức cọc.
        Booking full = order(farDeparture(null), 1, CheckoutForm.PLAN_FULL, false);
        assertThat(fresh(full).getDepositPercent()).isNull();
        assertThat(pays(full)).hasSize(1).allMatch(p -> p.getKind() == PaymentKind.FULL);
    }

    @Test
    void a_deposit_is_refused_when_too_close_to_departure_or_terms_are_not_agreed() {
        TourDeparture close = newDeparture(6, null, "1000000");
        assertThatThrownBy(() -> deposit(close, 1))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.deposit.notEligible"));
        assertThat(reload(close.getId()).getBookedSeats()).isZero();
        // Gần ngày đi thì vẫn trả đủ được.
        Booking full = order(close, 1, CheckoutForm.PLAN_FULL, false);
        assertThat(pays(full)).hasSize(1);

        TourDeparture far = farDeparture(null);
        assertThatThrownBy(() -> order(far, 1, CheckoutForm.PLAN_DEPOSIT, false))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.deposit.termsRequired"));
        assertThat(reload(far.getId()).getBookedSeats()).isZero();
    }

    @Test
    void an_unpaid_deposit_expires_after_24_hours_like_any_pending_order() {
        TourDeparture d = farDeparture(null);
        Booking b = deposit(d, 2);
        Booking old = fresh(b);
        old.setBookingDate(LocalDateTime.now().minusHours(25));
        bookings.save(old);

        expiryScheduler.expireUnpaidBookings();

        assertThat(fresh(b).getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(pays(b)).allMatch(p -> p.getStatus() == PaymentStatus.FAILED);
        assertThat(reload(d.getId()).getAvailableSeats()).isEqualTo(20);
    }

    @Test
    void the_balance_cannot_be_collected_before_the_deposit_and_completion_needs_everything_paid() {
        TourDeparture d = farDeparture(null);
        Booking b = deposit(d, 2);
        Payment balance = of(b, PaymentKind.BALANCE);
        assertThatThrownBy(() -> paymentService.markPaid(balance.getId(), b.getCode(), null))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.payment.balanceBeforeDeposit"));

        markPaid(b, PaymentKind.DEPOSIT);
        PaymentSummary afterDeposit = paymentService.summaryOf(fresh(b));
        assertThat(afterDeposit.state()).isEqualTo(PaymentState.DEPOSIT_PAID);
        assertThat(afterDeposit.paidTotal()).isEqualByComparingTo("600000");
        assertThat(afterDeposit.balanceDue()).isEqualByComparingTo("1400000");
        assertThat(afterDeposit.balanceDueDate()).isEqualTo(d.getDepartureDate().minusDays(3));
        bookingService.updateStatus(b.getCode(), BookingStatus.CONFIRMED, null, "xác nhận");

        // Tới ngày đi nhưng còn phần còn lại chưa thu: không hoàn thành được.
        moveDeparture(d.getId(), 0);
        assertThat(bookingService.validNextStatuses(bookingService.getDetailByCode(b.getCode())))
                .doesNotContain(BookingStatus.COMPLETED);
        assertThatThrownBy(() -> bookingService.updateStatus(b.getCode(), BookingStatus.COMPLETED, null, null))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.booking.complete.notFullyPaid"));

        markPaid(b, PaymentKind.BALANCE);
        assertThat(paymentService.stateOf(fresh(b))).isEqualTo(PaymentState.FULLY_PAID);
        bookingService.updateStatus(b.getCode(), BookingStatus.COMPLETED, null, null);
        assertThat(fresh(b).getStatus()).isEqualTo(BookingStatus.COMPLETED);
    }

    @Test
    void an_overdue_balance_cancels_the_order_keeps_the_deposit_and_a_second_run_changes_nothing() {
        TourDeparture d = farDeparture(null);
        Booking b = deposit(d, 2);
        markPaid(b, PaymentKind.DEPOSIT);
        setDue(b, LocalDate.now().minusDays(1));

        BalanceDueScheduler.RunResult first = balanceScheduler.runNow();
        assertThat(first.cancelled()).isGreaterThanOrEqualTo(1);
        assertThat(first.failed()).isZero();

        assertThat(fresh(b).getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(of(b, PaymentKind.DEPOSIT).getStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(of(b, PaymentKind.BALANCE).getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(pays(b)).noneMatch(p -> p.getKind() == PaymentKind.REFUND || p.getStatus() == PaymentStatus.REFUNDED);
        assertThat(reload(d.getId()).getAvailableSeats()).isEqualTo(20);
        List<BookingStatusHistory> history = histories.findByBookingCode(b.getCode());
        BookingStatusHistory last = history.get(history.size() - 1);
        assertThat(last.getToStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(last.getChangedBy()).isNull();
        assertThat(last.getReason()).isEqualTo(BookingService.BALANCE_OVERDUE_REASON);
        assertThat(events.stream(BalanceOverdueCancelledEvent.class))
                .extracting(BalanceOverdueCancelledEvent::bookingCode).contains(b.getCode());

        int paymentRows = pays(b).size();
        BalanceDueScheduler.RunResult second = balanceScheduler.runNow();
        assertThat(second.failed()).isZero();
        assertThat(second.cancelled()).isZero();
        assertThat(pays(b)).hasSize(paymentRows);
        assertThat(reload(d.getId()).getAvailableSeats()).isEqualTo(20);
        assertThat(events.stream(BalanceOverdueCancelledEvent.class)
                .filter(e -> e.bookingCode().equals(b.getCode())).count()).isEqualTo(1);
    }

    @Test
    void reminders_go_out_on_the_right_days_and_never_twice_in_one_day() {
        Booking twoDays = deposit(farDeparture(null), 1);
        markPaid(twoDays, PaymentKind.DEPOSIT);
        setDue(twoDays, LocalDate.now().plusDays(2));
        Booking today = deposit(farDeparture(null), 1);
        markPaid(today, PaymentKind.DEPOSIT);
        setDue(today, LocalDate.now());
        Booking later = deposit(farDeparture(null), 1);
        markPaid(later, PaymentKind.DEPOSIT);
        setDue(later, LocalDate.now().plusDays(5));

        BalanceDueScheduler.RunResult first = balanceScheduler.runNow();
        assertThat(first.reminded()).isGreaterThanOrEqualTo(2);
        List<String> reminded = events.stream(BalanceReminderEvent.class)
                .map(BalanceReminderEvent::bookingCode).toList();
        assertThat(reminded).contains(twoDays.getCode(), today.getCode()).doesNotContain(later.getCode());
        assertThat(of(twoDays, PaymentKind.BALANCE).getLastRemindedOn()).isEqualTo(LocalDate.now());
        assertThat(of(later, PaymentKind.BALANCE).getLastRemindedOn()).isNull();
        // Đúng hạn hôm nay thì vẫn là đơn còn mở (chưa quá hạn).
        assertThat(fresh(today).getStatus()).isNotEqualTo(BookingStatus.CANCELLED);

        balanceScheduler.runNow();
        assertThat(events.stream(BalanceReminderEvent.class)
                .filter(e -> e.bookingCode().equals(twoDays.getCode())).count()).isEqualTo(1);
        assertThat(events.stream(BalanceReminderEvent.class)
                .filter(e -> e.bookingCode().equals(today.getCode())).count()).isEqualTo(1);
    }

    @Test
    void a_self_cancel_while_gathering_refunds_the_whole_deposit_otherwise_the_usual_policy_applies() {
        TourDeparture gathering = farDeparture(10);
        Booking g = deposit(gathering, 1);
        markPaid(g, PaymentKind.DEPOSIT);
        BigDecimal paidG = of(g, PaymentKind.DEPOSIT).getAmount();
        moveDeparture(gathering.getId(), 6);

        bookingService.cancelBySelf(g.getCode(), customer("khanglehoang2602@gmail.com").getId());
        Payment refundG = of(g, PaymentKind.REFUND);
        assertThat(refundG.getAmount()).isEqualByComparingTo(paidG);
        assertThat(refundG.getStatus()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(of(g, PaymentKind.BALANCE).getStatus()).isEqualTo(PaymentStatus.FAILED);
        assertThat(paymentService.stateOf(fresh(g))).isEqualTo(PaymentState.REFUNDED);

        // Lịch không có ngưỡng, còn 6 ngày (< 7): hoàn 50% số đã thu.
        TourDeparture plain = farDeparture(null);
        Booking p = deposit(plain, 1);
        markPaid(p, PaymentKind.DEPOSIT);
        BigDecimal paidP = of(p, PaymentKind.DEPOSIT).getAmount();
        moveDeparture(plain.getId(), 6);
        bookingService.cancelBySelf(p.getCode(), customer("khanglehoang2602@gmail.com").getId());
        assertThat(of(p, PaymentKind.REFUND).getAmount()).isEqualByComparingTo(paidP.divide(BigDecimal.valueOf(2)));
    }

    @Test
    void an_underfilled_departure_refunds_the_whole_deposit() {
        TourDeparture d = farDeparture(5);
        Booking b = deposit(d, 2);
        markPaid(b, PaymentKind.DEPOSIT);
        BigDecimal paid = of(b, PaymentKind.DEPOSIT).getAmount();
        moveDeparture(d.getId(), 3);

        guaranteeScheduler.runNow();

        assertThat(fresh(b).getStatus()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(of(b, PaymentKind.REFUND).getAmount()).isEqualByComparingTo(paid);
        assertThat(of(b, PaymentKind.BALANCE).getStatus()).isEqualTo(PaymentStatus.FAILED);
    }

    @Test
    void the_admin_can_change_the_guest_count_after_a_deposit_but_not_below_what_was_collected() {
        TourDeparture d = farDeparture(null);
        Booking b = deposit(d, 2);
        markPaid(b, PaymentKind.DEPOSIT);
        Long detailId = bookings.findDetailByCode(b.getCode()).orElseThrow().getDetails().get(0).getId();

        // Thêm khách: cọc đã thu giữ nguyên, phần còn lại = tổng mới - đã thu.
        bookingService.updateDetailQuantity(b.getCode(), detailId, 3, 0, List.of("Khách thêm"), List.of());
        assertThat(fresh(b).getTotalAmount()).isEqualByComparingTo("3000000");
        assertThat(of(b, PaymentKind.DEPOSIT).getAmount()).isEqualByComparingTo("600000");
        assertThat(of(b, PaymentKind.BALANCE).getAmount()).isEqualByComparingTo("2400000");

        // Giảm khách khi tổng mới vẫn >= đã thu: phần còn lại co lại.
        bookingService.updateDetailQuantity(b.getCode(), detailId, 2, 0, List.of(), List.of());
        assertThat(of(b, PaymentKind.BALANCE).getAmount()).isEqualByComparingTo("1400000");

        // Thu nốt rồi giảm xuống dưới số đã thu: bị chặn và không đổi gì.
        markPaid(b, PaymentKind.BALANCE);
        bookingService.updateDetailQuantity(b.getCode(), detailId, 3, 0, List.of("Khách thêm 2"), List.of());
        assertThat(pays(b).stream().filter(p -> p.getStatus() == PaymentStatus.PENDING).toList())
                .hasSize(1).allMatch(p -> p.getKind() == PaymentKind.BALANCE
                        && p.getAmount().compareTo(new BigDecimal("1000000")) == 0);
        markPaid(b, PaymentKind.BALANCE);
        assertThatThrownBy(() -> bookingService.updateDetailQuantity(b.getCode(), detailId, 1, 0, List.of(), List.of()))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.booking.detailQuantity.belowPaid"));
        assertThat(fresh(b).getTotalAmount()).isEqualByComparingTo("3000000");
        assertThat(reload(d.getId()).getBookedSeats()).isEqualTo(3);

        // Đơn trả đủ đã thu thì vẫn khoá như cũ.
        TourDeparture fullDeparture = farDeparture(null);
        Booking full = order(fullDeparture, 2, CheckoutForm.PLAN_FULL, false);
        markPaid(full, PaymentKind.FULL);
        Long fullDetail = bookings.findDetailByCode(full.getCode()).orElseThrow().getDetails().get(0).getId();
        assertThatThrownBy(() -> bookingService.updateDetailQuantity(full.getCode(), fullDetail, 3, 0,
                List.of("Khách thêm"), List.of()))
                .isInstanceOfSatisfying(BusinessRuleException.class,
                        e -> assertThat(e.getMessageKey()).isEqualTo("error.booking.detailQuantity.hasPaidPayment"));
    }

    @Test
    void the_admin_filter_the_dashboard_warning_and_the_run_check_button_work() throws Exception {
        TourDeparture d = farDeparture(null);
        Booking open = deposit(d, 1);
        markPaid(open, PaymentKind.DEPOSIT);
        setDue(open, LocalDate.now().plusDays(1));
        Booking unpaid = deposit(farDeparture(null), 1);
        Booking full = order(farDeparture(null), 1, CheckoutForm.PLAN_FULL, false);
        markPaid(full, PaymentKind.FULL);

        List<String> codes = bookingService.adminSearch(null, null, true, 0).getContent().stream()
                .map(Booking::getCode).toList();
        assertThat(codes).contains(open.getCode()).doesNotContain(unpaid.getCode(), full.getCode());
        assertThat(bookingService.adminSearch(null, null, false, 0).getTotalElements())
                .isGreaterThan(codes.size());

        assertThat(paymentService.findBalanceDueSoon(2))
                .anyMatch(x -> x.bookingCode().equals(open.getCode()) && x.daysLeft() == 1);

        User admin = customer("admin@tourbooking.vn");
        String dashboard = mvc.perform(get("/admin").with(user(new CustomUserDetails(admin))))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("balanceDueSoon"))
                .andReturn().getResponse().getContentAsString();
        assertThat(dashboard).contains("</html>");
        String list = mvc.perform(get("/admin/bookings").param("depositOpen", "true")
                        .with(user(new CustomUserDetails(admin))))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("paymentSummaries"))
                .andReturn().getResponse().getContentAsString();
        assertThat(list).contains("</html>");
        String detail = mvc.perform(get("/admin/bookings/{code}", open.getCode())
                        .with(user(new CustomUserDetails(admin))))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("paymentSummary"))
                .andReturn().getResponse().getContentAsString();
        assertThat(detail).contains("</html>");

        mvc.perform(post("/admin/payments/run-check").with(csrf()).with(user(new CustomUserDetails(admin))))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void the_checkout_page_offers_the_plan_and_the_post_enforces_the_terms() throws Exception {
        TourDeparture d = farDeparture(null, "1234567");
        MockHttpSession session = new MockHttpSession();
        cartService.addByDeparture(session, d.getId(), 1, 0);
        User an = customer("khanglehoang2602@gmail.com");

        mvc.perform(get("/checkout").session(session).with(user(new CustomUserDetails(an))))
                .andExpect(status().isOk())
                .andExpect(model().attributeExists("paymentPlan"));
        var plan = paymentService.planForCart(cartService.getCart(session));
        assertThat(plan.depositAvailable()).isTrue();
        assertThat(plan.depositAmount()).isEqualByComparingTo("370000");
        assertThat(plan.balanceAmount()).isEqualByComparingTo("864567");
        assertThat(plan.balanceDueDate()).isEqualTo(d.getDepartureDate().minusDays(3));

        var base = post("/checkout").session(session).with(csrf()).with(user(new CustomUserDetails(an)))
                .param("customerName", "Khách thử nghiệm").param("customerEmail", "thu.nghiem@example.com")
                .param("customerPhone", "0900000001").param("paymentMethod", "Chuyển khoản ngân hàng")
                .param("paymentPlan", "DEPOSIT")
                .param("passengerGroups[0].departureId", String.valueOf(d.getId()))
                .param("passengerGroups[0].adults[0].fullName", "Người lớn 0");
        mvc.perform(base)
                .andExpect(status().isOk())
                .andExpect(model().attributeHasFieldErrors("checkoutForm", "agreeDepositTerms"))
                .andExpect(model().attributeExists("paymentPlan"));
        assertThat(reload(d.getId()).getBookedSeats()).isZero();

        mvc.perform(base.param("agreeDepositTerms", "true"))
                .andExpect(status().is3xxRedirection());
        assertThat(reload(d.getId()).getBookedSeats()).isEqualTo(1);
    }
}
