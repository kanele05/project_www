package vn.edu.iuh.fit.tourbooking.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.iuh.fit.tourbooking.dto.form.CheckoutForm;
import vn.edu.iuh.fit.tourbooking.dto.form.PassengerForm;
import vn.edu.iuh.fit.tourbooking.dto.form.PassengerGroupForm;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.Payment;
import vn.edu.iuh.fit.tourbooking.entity.PaymentKind;
import vn.edu.iuh.fit.tourbooking.entity.PaymentStatus;
import vn.edu.iuh.fit.tourbooking.entity.Tour;
import vn.edu.iuh.fit.tourbooking.entity.TourDeparture;
import vn.edu.iuh.fit.tourbooking.entity.User;
import vn.edu.iuh.fit.tourbooking.repository.TourDepartureRepository;
import vn.edu.iuh.fit.tourbooking.repository.TourRepository;
import vn.edu.iuh.fit.tourbooking.repository.UserRepository;
import vn.edu.iuh.fit.tourbooking.security.CustomUserDetails;
import vn.edu.iuh.fit.tourbooking.service.BookingService;
import vn.edu.iuh.fit.tourbooking.service.CartService;
import vn.edu.iuh.fit.tourbooking.service.PaymentService;
import vn.edu.iuh.fit.tourbooking.session.Cart;
import vn.edu.iuh.fit.tourbooking.session.CartItem;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Giao diện đặt cọc: các trang render đủ khối phương án, tình trạng thanh toán, bộ lọc và cảnh báo (đủ </html>, không thiếu khoá câu chữ).
@SpringBootTest(properties = {"GEMINI_API_KEY=", "AI_ENABLED="})
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "h2"})
class DepositPagesTest {

    private static final AtomicInteger FAR = new AtomicInteger(1500);
    private static final AtomicInteger TOUR = new AtomicInteger(3);

    @Autowired MockMvc mvc;
    @Autowired TourRepository tours;
    @Autowired TourDepartureRepository departures;
    @Autowired UserRepository users;
    @Autowired BookingService bookingService;
    @Autowired CartService cartService;
    @Autowired PaymentService paymentService;

    private TourDeparture departure(int daysAhead) {
        Tour tour = tours.findById(10L + (TOUR.incrementAndGet() % 10)).orElseThrow();
        LocalDate go = LocalDate.now().plusDays(daysAhead);
        return departures.save(new TourDeparture(tour, go, go.plusDays(2), 20,
                new BigDecimal("1234567"), new BigDecimal("500000")));
    }

    private TourDeparture farDeparture() {
        return departure(FAR.incrementAndGet());
    }

    private CustomUserDetails an() {
        return new CustomUserDetails(users.findByEmail("khanglehoang2602@gmail.com").orElseThrow());
    }

    private CustomUserDetails admin() {
        return new CustomUserDetails(users.findByEmail("admin@tourbooking.vn").orElseThrow());
    }

    private Booking depositOrder(TourDeparture d) {
        Cart cart = new Cart();
        cart.addOrMerge(new CartItem(departures.findWithTourById(d.getId()).orElseThrow(), 1, 0));
        CheckoutForm form = new CheckoutForm();
        form.setCustomerName("Khách thử nghiệm");
        form.setCustomerEmail("thu.nghiem@example.com");
        form.setCustomerPhone("0900000001");
        form.setPaymentMethod("Chuyển khoản ngân hàng");
        form.setPaymentPlan(CheckoutForm.PLAN_DEPOSIT);
        form.setAgreeDepositTerms(true);
        PassengerGroupForm group = new PassengerGroupForm();
        group.setDepartureId(d.getId());
        PassengerForm p = new PassengerForm();
        p.setFullName("Người lớn 0");
        group.getAdults().add(p);
        form.getPassengerGroups().add(group);
        return bookingService.placeOrder(users.findByEmail("khanglehoang2602@gmail.com").orElseThrow().getId(), form, cart);
    }

    private void markPaid(Booking b, PaymentKind kind) {
        Payment p = paymentService.findByBookingId(b.getId()).stream()
                .filter(x -> x.getKind() == kind && x.getStatus() == PaymentStatus.PENDING)
                .findFirst().orElseThrow();
        paymentService.markPaid(p.getId(), b.getCode(), "TXN-" + p.getId());
    }

    private String body(org.springframework.test.web.servlet.RequestBuilder request) throws Exception {
        String html = mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(html).contains("</html>").doesNotContain("??");
        return html;
    }

    @Test
    void checkout_shows_both_plans_and_keeps_the_choice_when_the_post_fails() throws Exception {
        TourDeparture d = farDeparture();
        MockHttpSession session = new MockHttpSession();
        cartService.addByDeparture(session, d.getId(), 1, 0);

        String page = body(get("/checkout").session(session).with(user(an())));
        assertThat(page).contains("data-plan-box").contains("plan-option")
                .contains("value=\"FULL\"").contains("value=\"DEPOSIT\"")
                .contains("370.000").contains("864.567")
                .contains(d.getDepartureDate().minusDays(3).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")))
                .contains("agreeDepositTerms").contains("data-deposit-only");

        String failed = body(post("/checkout").session(session).with(csrf()).with(user(an()))
                .param("customerName", "Khách thử nghiệm").param("customerEmail", "thu.nghiem@example.com")
                .param("customerPhone", "0900000001").param("paymentMethod", "Chuyển khoản ngân hàng")
                .param("paymentPlan", "DEPOSIT")
                .param("passengerGroups[0].departureId", String.valueOf(d.getId()))
                .param("passengerGroups[0].adults[0].fullName", "Người lớn 0"));
        assertThat(failed).contains("text-danger").contains("is-invalid");
        assertThat(failed).containsPattern("value=\"DEPOSIT\"\\s+checked");
    }

    @Test
    void checkout_hides_the_deposit_option_and_says_why_when_the_departure_is_too_close() throws Exception {
        TourDeparture near = departure(8);
        MockHttpSession session = new MockHttpSession();
        cartService.addByDeparture(session, near.getId(), 1, 0);

        String page = body(get("/checkout").session(session).with(user(an())));
        assertThat(page).contains("data-plan-box").contains("value=\"FULL\"")
                .doesNotContain("value=\"DEPOSIT\"").doesNotContain("data-deposit-only")
                .contains("bi-info-circle");
    }

    @Test
    void customer_pages_show_payment_state_progress_and_the_balance_box() throws Exception {
        Booking b = depositOrder(farDeparture());
        markPaid(b, PaymentKind.DEPOSIT);

        String list = body(get("/account/bookings").with(user(an())));
        assertThat(list).contains(b.getCode()).contains("bg-info");

        String detail = body(get("/account/bookings/{code}", b.getCode()).with(user(an())));
        assertThat(detail).contains("balance-callout").contains("pay-progress").contains("role=\"progressbar\"")
                .contains("864.567")
                .contains("balance-pay-early").contains("ghi rõ mã đơn " + b.getCode());

        bookingService.cancelBySelf(b.getCode(), users.findByEmail("khanglehoang2602@gmail.com").orElseThrow().getId());
        String cancelled = body(get("/account/bookings/{code}", b.getCode()).with(user(an())));
        assertThat(cancelled).doesNotContain("balance-callout").doesNotContain("balance-pay-early").contains("pay-progress");
    }

    @Test
    void admin_pages_filter_warn_and_block_the_balance_before_the_deposit() throws Exception {
        Booking b = depositOrder(farDeparture());

        String list = body(get("/admin/bookings").param("depositOpen", "true").with(user(admin())));
        assertThat(list).contains("name=\"depositOpen\"").containsPattern("name=\"depositOpen\"[^>]*checked")
                .contains("/admin/payments/run-check").contains("name=\"returnTo\"").contains("data-confirm");

        String before = body(get("/admin/bookings/{code}", b.getCode()).with(user(admin())));
        assertThat(before).contains("pay-progress");
        // Chỉ khoản đặt cọc có nút "đã thu"; khoản phần còn lại chỉ có gợi ý.
        assertThat(before.split("mark-paid", -1).length - 1).isEqualTo(1);

        markPaid(b, PaymentKind.DEPOSIT);
        String after = body(get("/admin/bookings/{code}", b.getCode()).with(user(admin())));
        assertThat(after.split("mark-paid", -1).length - 1).isEqualTo(1);

        String dashboard = body(get("/admin").with(user(admin())));
        assertThat(dashboard).contains("id=\"balanceDueSoon\"").contains("/admin/payments/run-check");
    }
}
