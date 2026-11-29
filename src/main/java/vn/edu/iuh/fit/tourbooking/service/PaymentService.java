package vn.edu.iuh.fit.tourbooking.service;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.edu.iuh.fit.tourbooking.config.AppProperties;
import vn.edu.iuh.fit.tourbooking.dto.view.BalanceNotice;
import vn.edu.iuh.fit.tourbooking.dto.view.PaymentPlanView;
import vn.edu.iuh.fit.tourbooking.dto.view.PaymentSummary;
import vn.edu.iuh.fit.tourbooking.entity.Booking;
import vn.edu.iuh.fit.tourbooking.entity.BookingStatus;
import vn.edu.iuh.fit.tourbooking.entity.Payment;
import vn.edu.iuh.fit.tourbooking.entity.PaymentKind;
import vn.edu.iuh.fit.tourbooking.entity.PaymentMethod;
import vn.edu.iuh.fit.tourbooking.entity.PaymentState;
import vn.edu.iuh.fit.tourbooking.entity.PaymentStatus;
import vn.edu.iuh.fit.tourbooking.event.BalanceReminderEvent;
import vn.edu.iuh.fit.tourbooking.exception.BusinessRuleException;
import vn.edu.iuh.fit.tourbooking.exception.ResourceNotFoundException;
import vn.edu.iuh.fit.tourbooking.repository.BookingRepository;
import vn.edu.iuh.fit.tourbooking.repository.PaymentRepository;
import vn.edu.iuh.fit.tourbooking.session.Cart;
import vn.edu.iuh.fit.tourbooking.session.CartItem;
import vn.edu.iuh.fit.tourbooking.util.MessageHelper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
// Nghiệp vụ các lần thanh toán của đơn: sinh khoản PENDING (trả đủ hoặc cọc + phần còn lại), đồng bộ khi đổi số khách, đánh dấu đã thu, hoàn tiền, tình trạng thanh toán, nhắc hạn.
public class PaymentService {

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final EntityManager entityManager;
    private final MessageHelper messages;
    private final AppProperties appProperties;
    private final ApplicationEventPublisher eventPublisher;

    // Đơn còn mở (chưa hoàn thành/huỷ) dùng cho dòng nhắc và cảnh báo.
    public record BalanceDueSoon(String bookingCode, String customerName, BigDecimal amount,
                                 LocalDate dueDate, long daysLeft) {
    }

    // Suy ra enum PaymentMethod từ câu dịch hiển thị đã lưu trong booking.paymentMethod (so khớp theo ngôn ngữ hiện tại).
    private PaymentMethod resolveMethod(String displayText) {
        if (displayText == null) {
            return PaymentMethod.BANK_TRANSFER;
        }
        String trimmed = displayText.trim();
        if (trimmed.equals(messages.get("checkout.payment.cash"))) {
            return PaymentMethod.CASH;
        }
        if (trimmed.equals(messages.get("checkout.payment.momo"))) {
            return PaymentMethod.MOMO;
        }
        return PaymentMethod.BANK_TRANSFER;
    }

    // Tiền cọc = tổng x % làm tròn tới 1.000 đ (HALF_UP).
    public BigDecimal depositAmountOf(BigDecimal total, int percent) {
        return total.multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP)
                .divide(THOUSAND, 0, RoundingMode.HALF_UP)
                .multiply(THOUSAND);
    }

    // Hạn trả phần còn lại = ngày khởi hành sớm nhất - balanceDueDaysBefore.
    public LocalDate balanceDueDateOf(LocalDate earliestDeparture) {
        return earliestDeparture.minusDays(appProperties.booking().balanceDueDaysBefore());
    }

    // Ngày khởi hành sớm nhất của các dòng trong đơn.
    private LocalDate earliestDeparture(Booking booking) {
        return booking.getDetails().stream()
                .map(d -> d.getDeparture().getDepartureDate())
                .min(Comparator.naturalOrder())
                .orElseThrow();
    }

    // Phương án thanh toán cho một tổng tiền và ngày đi sớm nhất: đủ điều kiện cọc (đủ số ngày, tiền cọc hợp lệ) thì kèm số tiền cọc, phần còn lại, hạn.
    public PaymentPlanView planFor(BigDecimal total, LocalDate earliestDeparture) {
        AppProperties.Booking cfg = appProperties.booking();
        int percent = cfg.depositPercent();
        BigDecimal deposit = depositAmountOf(total, percent);
        BigDecimal balance = total.subtract(deposit);
        LocalDate due = balanceDueDateOf(earliestDeparture);
        String reason = null;
        if (earliestDeparture.isBefore(LocalDate.now().plusDays(cfg.depositMinDays()))) {
            reason = messages.get("checkout.deposit.reason.tooSoon", cfg.depositMinDays());
        } else if (deposit.signum() <= 0 || deposit.compareTo(total) >= 0) {
            reason = messages.get("checkout.deposit.reason.tooSmall");
        }
        return new PaymentPlanView(reason == null, percent, cfg.depositMinDays(), total, deposit, balance, due,
                earliestDeparture, reason);
    }

    // Phương án thanh toán của giỏ hiện tại (chưa trừ mã giảm giá); giỏ rỗng trả null.
    public PaymentPlanView planForCart(Cart cart) {
        LocalDate earliest = cart.getItems().stream().map(CartItem::getDepartureDate)
                .min(Comparator.naturalOrder()).orElse(null);
        return earliest == null ? null : planFor(cart.getTotalAmount(), earliest);
    }

    // Sinh khoản thu PENDING ngay khi đặt tour, cùng giao dịch với đơn: một khoản FULL, hoặc DEPOSIT + BALANCE (có hạn) nếu đơn đặt cọc.
    @Transactional
    public Payment createPendingForBooking(Booking booking) {
        PaymentMethod method = resolveMethod(booking.getPaymentMethod());
        if (!booking.isDepositOrder()) {
            Payment saved = paymentRepository.save(
                    new Payment(booking, booking.getTotalAmount(), method, PaymentKind.FULL));
            log.info("Đơn {} sinh khoản thu {} đ ({})", booking.getCode(), saved.getAmount(), saved.getMethod());
            return saved;
        }
        BigDecimal deposit = depositAmountOf(booking.getTotalAmount(), booking.getDepositPercent());
        Payment depositPayment = paymentRepository.save(new Payment(booking, deposit, method, PaymentKind.DEPOSIT));
        Payment balance = new Payment(booking, booking.getTotalAmount().subtract(deposit), method, PaymentKind.BALANCE);
        balance.setDueDate(balanceDueDateOf(earliestDeparture(booking)));
        paymentRepository.save(balance);
        log.info("Đơn {} sinh khoản cọc {} đ + phần còn lại {} đ (hạn {})",
                booking.getCode(), deposit, balance.getAmount(), balance.getDueDate());
        return depositPayment;
    }

    @Transactional(readOnly = true)
    public List<Payment> findByBookingId(Long bookingId) {
        return paymentRepository.findByBookingIdOrderByIdAsc(bookingId);
    }

    // Đồng bộ các khoản PENDING theo tổng đơn mới (gọi sau khi sửa số khách): đơn trả đủ thì khoản FULL = tổng; đơn cọc thì cọc chưa thu tính lại theo %, phần còn lại = tổng - đã thu - cọc chưa thu.
    @Transactional
    public void syncPendingAmount(Booking booking) {
        List<Payment> all = paymentRepository.findByBookingIdOrderByIdAsc(booking.getId());
        BigDecimal total = booking.getTotalAmount();
        if (!booking.isDepositOrder()) {
            all.stream().filter(p -> p.getStatus() == PaymentStatus.PENDING)
                    .forEach(p -> {
                        p.setAmount(total);
                        log.info("Đơn {}: đồng bộ khoản thu PENDING id={} thành {} đ",
                                booking.getCode(), p.getId(), p.getAmount());
                    });
            return;
        }
        BigDecimal paid = sumByStatus(all, PaymentStatus.PAID);
        Optional<Payment> pendingDeposit = all.stream()
                .filter(p -> p.getKind() == PaymentKind.DEPOSIT && p.getStatus() == PaymentStatus.PENDING)
                .findFirst();
        BigDecimal depositDue = BigDecimal.ZERO;
        if (pendingDeposit.isPresent()) {
            depositDue = depositAmountOf(total, booking.getDepositPercent());
            pendingDeposit.get().setAmount(depositDue);
        }
        BigDecimal remaining = total.subtract(paid).subtract(depositDue);
        Optional<Payment> pendingBalance = all.stream()
                .filter(p -> p.getKind() == PaymentKind.BALANCE && p.getStatus() == PaymentStatus.PENDING)
                .findFirst();
        if (remaining.signum() > 0) {
            if (pendingBalance.isPresent()) {
                pendingBalance.get().setAmount(remaining);
            } else {
                Payment extra = new Payment(booking, remaining,
                        resolveMethod(booking.getPaymentMethod()), PaymentKind.BALANCE);
                extra.setDueDate(balanceDueDateOf(earliestDeparture(booking)));
                paymentRepository.save(extra);
            }
        } else if (pendingBalance.isPresent()) {
            pendingBalance.get().setStatus(PaymentStatus.FAILED);
            pendingBalance.get().setNote(messages.get("payment.note.balanceWaived"));
        }
        log.info("Đơn {}: đồng bộ lịch thanh toán theo tổng {} đ (đã thu {} đ)", booking.getCode(), total, paid);
    }

    private BigDecimal sumByStatus(List<Payment> payments, PaymentStatus status) {
        return payments.stream().filter(p -> p.getStatus() == status)
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // Chuyển các khoản PENDING sang FAILED khi đơn bị huỷ (PaymentStatus không có trạng thái "đã huỷ" riêng).
    @Transactional
    public void cancelPendingForBooking(Booking booking) {
        cancelPendingForBooking(booking, "payment.note.cancelledByBookingCancel");
    }

    // Như trên nhưng chọn câu ghi chú (ví dụ quá hạn trả phần còn lại).
    @Transactional
    public void cancelPendingForBooking(Booking booking, String noteKey) {
        paymentRepository.findByBookingIdOrderByIdAsc(booking.getId()).stream()
                .filter(p -> p.getStatus() == PaymentStatus.PENDING)
                .forEach(p -> {
                    p.setStatus(PaymentStatus.FAILED);
                    p.setNote(messages.get(noteKey));
                    log.info("Đơn {}: đóng khoản thu PENDING id={} do đơn bị huỷ",
                            booking.getCode(), p.getId());
                });
    }

    @Transactional(readOnly = true)
    public boolean hasPaidPayment(Long bookingId) {
        return paymentRepository.findByBookingIdOrderByIdAsc(bookingId).stream()
                .anyMatch(p -> p.getStatus() == PaymentStatus.PAID);
    }

    // Đơn có khoản trả đủ (FULL) đã thu chưa - đơn trả đủ đã thu thì admin không sửa số khách.
    @Transactional(readOnly = true)
    public boolean hasPaidFullPayment(Long bookingId) {
        return paymentRepository.findByBookingIdOrderByIdAsc(bookingId).stream()
                .anyMatch(p -> p.getKind() == PaymentKind.FULL && p.getStatus() == PaymentStatus.PAID);
    }

    // Đã thu đủ: không còn khoản PENDING và tổng PAID >= tổng đơn (điều kiện chuyển HOÀN THÀNH).
    @Transactional(readOnly = true)
    public boolean isFullyPaid(Booking booking) {
        List<Payment> all = paymentRepository.findByBookingIdOrderByIdAsc(booking.getId());
        return all.stream().noneMatch(p -> p.getStatus() == PaymentStatus.PENDING)
                && sumByStatus(all, PaymentStatus.PAID).compareTo(booking.getTotalAmount()) >= 0;
    }

    @Transactional(readOnly = true)
    public BigDecimal paidTotal(Long bookingId) {
        return paymentRepository.findByBookingIdOrderByIdAsc(bookingId).stream()
                .filter(p -> p.getStatus() == PaymentStatus.PAID)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    // Hoàn một phần trăm số tiền đã thu (nếu có), ghi thành một khoản REFUNDED (kind=REFUND) riêng - không sửa khoản PAID gốc.
    @Transactional
    public void refundIfPaid(Booking booking, int refundPercent, String note) {
        if (refundPercent <= 0) {
            return;
        }
        BigDecimal paidTotal = paidTotal(booking.getId());
        if (paidTotal.signum() <= 0) {
            return;
        }
        BigDecimal refundAmount = paidTotal
                .multiply(BigDecimal.valueOf(refundPercent))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
        if (refundAmount.signum() <= 0) {
            return;
        }

        Payment refund = new Payment(booking, refundAmount,
                resolveMethod(booking.getPaymentMethod()), PaymentKind.REFUND);
        refund.setStatus(PaymentStatus.REFUNDED);
        refund.setPaidAt(LocalDateTime.now());
        refund.setNote(note);
        paymentRepository.save(refund);

        log.info("Đơn {}: hoàn {} đ ({}% của {} đ đã thu) - {}",
                booking.getCode(), refundAmount, refundPercent, paidTotal, note);
    }

    @Transactional(readOnly = true)
    public Payment getById(Long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("khoản thanh toán", id));
    }

    // Đánh dấu một khoản đã thu tiền: khoá đơn (PESSIMISTIC_WRITE + refresh), kiểm đúng đơn/đúng trạng thái PENDING, khoản phần còn lại chỉ sau khi cọc đã thu, và mã giao dịch chưa dùng.
    @Transactional
    public void markPaid(Long paymentId, String bookingCode, String txnRef) {
        Booking booking = bookingRepository.findByCodeForUpdate(bookingCode)
                .orElseThrow(() -> ResourceNotFoundException.of("đơn đặt tour", bookingCode));
        entityManager.refresh(booking);

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BusinessRuleException("error.payment.bookingCancelled", bookingCode);
        }

        Payment payment = getById(paymentId);

        if (!payment.getBooking().getCode().equals(bookingCode)) {
            throw new BusinessRuleException("error.payment.bookingMismatch", paymentId, bookingCode);
        }
        if (payment.getStatus() != PaymentStatus.PENDING) {

            throw new BusinessRuleException("error.payment.notPending",
                    messages.get(payment.getStatus().getMessageKey()));
        }
        if (payment.getKind() == PaymentKind.BALANCE
                && paymentRepository.findByBookingIdOrderByIdAsc(booking.getId()).stream()
                .noneMatch(p -> p.getKind() == PaymentKind.DEPOSIT && p.getStatus() == PaymentStatus.PAID)) {
            throw new BusinessRuleException("error.payment.balanceBeforeDeposit");
        }

        String normalized = (txnRef == null || txnRef.isBlank()) ? null : txnRef.trim();

        if (normalized != null) {
            paymentRepository.findByTxnRef(normalized)
                    .filter(existing -> !existing.getId().equals(paymentId))
                    .ifPresent(existing -> {
                        throw new BusinessRuleException("error.payment.txnRefExists", normalized);
                    });
        }

        payment.markPaid(normalized);
        log.info("Khoản thanh toán id={} (đơn {}) đã được đánh dấu thu tiền",
                paymentId, payment.getBooking().getCode());
    }

    // Tình trạng thanh toán suy ra của đơn (không lưu).
    @Transactional(readOnly = true)
    public PaymentState stateOf(Booking booking) {
        return summaryOf(booking).state();
    }

    // Tình trạng + số liệu thanh toán (đã thu, còn phải thu, hạn) của một đơn.
    @Transactional(readOnly = true)
    public PaymentSummary summaryOf(Booking booking) {
        return summaryOf(booking, paymentRepository.findByBookingIdOrderByIdAsc(booking.getId()));
    }

    // Tình trạng thanh toán của cả một trang đơn bằng một truy vấn (khoá = id đơn).
    @Transactional(readOnly = true)
    public Map<Long, PaymentSummary> summariesOf(Collection<Booking> bookings) {
        Map<Long, PaymentSummary> result = new HashMap<>();
        if (bookings.isEmpty()) {
            return result;
        }
        Map<Long, List<Payment>> byBooking = new HashMap<>();
        paymentRepository.findByBookingIdIn(bookings.stream().map(Booking::getId).toList())
                .forEach(p -> byBooking.computeIfAbsent(p.getBooking().getId(), k -> new ArrayList<>()).add(p));
        for (Booking b : bookings) {
            result.put(b.getId(), summaryOf(b, byBooking.getOrDefault(b.getId(), List.of())));
        }
        return result;
    }

    private PaymentSummary summaryOf(Booking booking, List<Payment> payments) {
        BigDecimal total = booking.getTotalAmount();
        BigDecimal paid = sumByStatus(payments, PaymentStatus.PAID);
        PaymentState state;
        if (payments.stream().anyMatch(p -> p.getKind() == PaymentKind.REFUND)) {
            state = PaymentState.REFUNDED;
        } else if (paid.signum() > 0 && paid.compareTo(total) >= 0) {
            state = PaymentState.FULLY_PAID;
        } else if (paid.signum() > 0) {
            state = PaymentState.DEPOSIT_PAID;
        } else {
            state = PaymentState.UNPAID;
        }
        BigDecimal due = sumByStatus(payments, PaymentStatus.PENDING);
        LocalDate dueDate = payments.stream()
                .filter(p -> p.getKind() == PaymentKind.BALANCE && p.getStatus() == PaymentStatus.PENDING)
                .map(Payment::getDueDate).filter(Objects::nonNull)
                .min(Comparator.naturalOrder()).orElse(null);
        BigDecimal deposit = payments.stream()
                .filter(p -> p.getKind() == PaymentKind.DEPOSIT
                        && (p.getStatus() == PaymentStatus.PAID || p.getStatus() == PaymentStatus.PENDING))
                .map(Payment::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        int percent = total.signum() <= 0 ? 0
                : Math.min(100, paid.multiply(BigDecimal.valueOf(100)).divide(total, 0, RoundingMode.FLOOR).intValue());
        return new PaymentSummary(state, total, paid, due, dueDate, booking.isDepositOrder(), deposit, percent);
    }

    // Đơn còn phần còn lại tới hạn trong tối đa withinDays ngày (kể cả đã quá hạn chờ bộ hẹn giờ xử lý) - cảnh báo bảng điều khiển.
    @Transactional(readOnly = true)
    public List<BalanceDueSoon> findBalanceDueSoon(int withinDays) {
        LocalDate today = LocalDate.now();
        return paymentRepository.findOpenBalanceDueUntil(today.plusDays(withinDays)).stream()
                .map(p -> new BalanceDueSoon(p.getBooking().getCode(), p.getBooking().getCustomerName(),
                        p.getAmount(), p.getDueDate(), ChronoUnit.DAYS.between(today, p.getDueDate())))
                .toList();
    }

    // Mã các đơn còn mở có khoản phần còn lại quá hạn (hạn < hôm nay).
    @Transactional(readOnly = true)
    public List<String> findOverdueBalanceBookingCodes() {
        return paymentRepository.findOverdueBalanceBookingCodes(LocalDate.now());
    }

    // Đơn còn khoản BALANCE PENDING quá hạn không (kiểm lại trong giao dịch huỷ để chạy lại không đổi gì).
    @Transactional(readOnly = true)
    public boolean hasOverdueBalance(Long bookingId) {
        LocalDate today = LocalDate.now();
        return paymentRepository.findByBookingIdOrderByIdAsc(bookingId).stream()
                .anyMatch(p -> p.getKind() == PaymentKind.BALANCE && p.getStatus() == PaymentStatus.PENDING
                        && p.getDueDate() != null && p.getDueDate().isBefore(today));
    }

    // Id các khoản phần còn lại cần nhắc hôm nay (còn đúng balanceReminderDaysBefore ngày hoặc đúng ngày hạn, chưa nhắc hôm nay).
    @Transactional(readOnly = true)
    public List<Long> findBalanceReminderIds() {
        LocalDate today = LocalDate.now();
        return paymentRepository.findBalanceReminderIds(today,
                today.plusDays(appProperties.booking().balanceReminderDaysBefore()));
    }

    // Ghi nhận đã nhắc một khoản phần còn lại và phát sự kiện gửi thư sau commit; trả false nếu không còn cần nhắc (chạy lại không gửi trùng).
    @Transactional
    public boolean markReminded(Long paymentId) {
        Payment payment = paymentRepository.findById(paymentId).orElse(null);
        if (payment == null) {
            return false;
        }
        String code = payment.getBooking().getCode();
        Booking booking = bookingRepository.findByCodeForUpdate(code).orElse(null);
        if (booking == null) {
            return false;
        }
        entityManager.refresh(booking);
        entityManager.refresh(payment);
        LocalDate today = LocalDate.now();
        LocalDate due = payment.getDueDate();
        boolean dueNow = due != null && (due.equals(today)
                || due.minusDays(appProperties.booking().balanceReminderDaysBefore()).equals(today));
        if (payment.getKind() != PaymentKind.BALANCE || payment.getStatus() != PaymentStatus.PENDING
                || booking.getStatus().isFinal() || !dueNow || today.equals(payment.getLastRemindedOn())) {
            return false;
        }
        payment.setLastRemindedOn(today);
        eventPublisher.publishEvent(new BalanceReminderEvent(code));
        log.info("Đơn {}: nhắc trả phần còn lại {} đ, hạn {}", code, payment.getAmount(), due);
        return true;
    }

    // Nội dung thư nhắc: khoản phần còn lại đang chờ của đơn; null nếu không còn.
    @Transactional(readOnly = true)
    public BalanceNotice reminderNoticeOf(Long bookingId) {
        List<Payment> all = paymentRepository.findByBookingIdOrderByIdAsc(bookingId);
        return all.stream()
                .filter(p -> p.getKind() == PaymentKind.BALANCE && p.getStatus() == PaymentStatus.PENDING)
                .findFirst()
                .map(p -> new BalanceNotice(p.getAmount(), p.getDueDate(), sumByStatus(all, PaymentStatus.PAID),
                        LocalDate.now().equals(p.getDueDate())))
                .orElse(null);
    }

    // Nội dung thư huỷ quá hạn: khoản phần còn lại vừa chuyển FAILED và khoản cọc bị giữ; null nếu không có.
    @Transactional(readOnly = true)
    public BalanceNotice overdueNoticeOf(Long bookingId) {
        List<Payment> all = paymentRepository.findByBookingIdOrderByIdAsc(bookingId);
        return all.stream()
                .filter(p -> p.getKind() == PaymentKind.BALANCE && p.getStatus() == PaymentStatus.FAILED)
                .reduce((first, second) -> second)
                .map(p -> new BalanceNotice(p.getAmount(), p.getDueDate(),
                        sumByStatus(all, PaymentStatus.PAID), false))
                .orElse(null);
    }
}
