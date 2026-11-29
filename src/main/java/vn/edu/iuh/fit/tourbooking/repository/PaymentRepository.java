package vn.edu.iuh.fit.tourbooking.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.edu.iuh.fit.tourbooking.entity.Payment;
import vn.edu.iuh.fit.tourbooking.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
// Truy vấn các lần thanh toán của đơn hàng.
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findByBookingIdOrderByIdAsc(Long bookingId);

    Optional<Payment> findByTxnRef(String txnRef);

    long countByBookingId(Long bookingId);

    long countByStatus(PaymentStatus status);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p "
            + "WHERE p.booking.id = :bookingId AND p.status = :status")
    BigDecimal sumAmountByBookingAndStatus(@Param("bookingId") Long bookingId,
                                           @Param("status") PaymentStatus status);

    List<Payment> findByBookingIdIn(Collection<Long> bookingIds);

    // Mã các đơn còn mở (CHỜ/ĐÃ XÁC NHẬN) có khoản BALANCE đang chờ mà hạn < hôm nay.
    @Query("""
            SELECT DISTINCT p.booking.code FROM Payment p
            WHERE p.kind = vn.edu.iuh.fit.tourbooking.entity.PaymentKind.BALANCE
              AND p.status = vn.edu.iuh.fit.tourbooking.entity.PaymentStatus.PENDING
              AND p.dueDate < :today
              AND p.booking.status IN (vn.edu.iuh.fit.tourbooking.entity.BookingStatus.PENDING,
                                       vn.edu.iuh.fit.tourbooking.entity.BookingStatus.CONFIRMED)
            """)
    List<String> findOverdueBalanceBookingCodes(@Param("today") LocalDate today);

    // Id khoản BALANCE đang chờ có hạn đúng hôm nay hoặc đúng ngày nhắc, chưa nhắc hôm nay.
    @Query("""
            SELECT p.id FROM Payment p
            WHERE p.kind = vn.edu.iuh.fit.tourbooking.entity.PaymentKind.BALANCE
              AND p.status = vn.edu.iuh.fit.tourbooking.entity.PaymentStatus.PENDING
              AND (p.dueDate = :today OR p.dueDate = :reminderDue)
              AND (p.lastRemindedOn IS NULL OR p.lastRemindedOn <> :today)
              AND p.booking.status IN (vn.edu.iuh.fit.tourbooking.entity.BookingStatus.PENDING,
                                       vn.edu.iuh.fit.tourbooking.entity.BookingStatus.CONFIRMED)
            ORDER BY p.id
            """)
    List<Long> findBalanceReminderIds(@Param("today") LocalDate today, @Param("reminderDue") LocalDate reminderDue);

    // Khoản BALANCE đang chờ của đơn còn mở có hạn <= until, kèm đơn - bảng cảnh báo bảng điều khiển.
    @Query("""
            SELECT p FROM Payment p JOIN FETCH p.booking b
            WHERE p.kind = vn.edu.iuh.fit.tourbooking.entity.PaymentKind.BALANCE
              AND p.status = vn.edu.iuh.fit.tourbooking.entity.PaymentStatus.PENDING
              AND p.dueDate <= :until
              AND b.status IN (vn.edu.iuh.fit.tourbooking.entity.BookingStatus.PENDING,
                               vn.edu.iuh.fit.tourbooking.entity.BookingStatus.CONFIRMED)
            ORDER BY p.dueDate ASC, p.id ASC
            """)
    List<Payment> findOpenBalanceDueUntil(@Param("until") LocalDate until);
}
