package vn.edu.iuh.fit.tourbooking.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

// Một lịch khởi hành cụ thể: ngày đi, giá, số chỗ còn lại - thứ khách hàng thực sự đặt.
@Entity
@Table(
        name = "tour_departures",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_tour_departures_tour_date",
                columnNames = {"tour_id", "departure_date"}),
        indexes = @Index(name = "idx_tour_departures_date", columnList = "departure_date")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TourDeparture extends Auditable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tour_id", nullable = false,
            foreignKey = @ForeignKey(name = "fk_tour_departures_tour"))
    private Tour tour;

    @Column(name = "departure_date", nullable = false)
    private LocalDate departureDate;

    @Column(name = "return_date", nullable = false)
    private LocalDate returnDate;

    @Column(name = "total_seats", nullable = false)
    private Integer totalSeats;

    @Column(name = "available_seats", nullable = false)
    private Integer availableSeats;

    @Column(name = "price_adult", nullable = false, precision = 15, scale = 2)
    private BigDecimal priceAdult;

    @Column(name = "price_child", nullable = false, precision = 15, scale = 2)
    private BigDecimal priceChild;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "min_participants")
    private Integer minParticipants;

    @Column(name = "guarantee_status", length = 20)
    private GuaranteeStatus guaranteeStatus;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    public TourDeparture(Tour tour, LocalDate departureDate, LocalDate returnDate,
                         Integer totalSeats, BigDecimal priceAdult, BigDecimal priceChild) {
        this.tour = tour;
        this.departureDate = departureDate;
        this.returnDate = returnDate;
        this.totalSeats = totalSeats;
        this.availableSeats = totalSeats;
        this.priceAdult = priceAdult;
        this.priceChild = priceChild;
    }

    public boolean hasEnoughSeats(int seats) {
        return availableSeats != null && availableSeats >= seats;
    }

    // Còn đặt được không: đang bán, chưa quá hạn chót (cutoffDays), và còn chỗ.
    public boolean isBookable(int cutoffDays) {
        return active
                && departureDate != null
                && !departureDate.isBefore(LocalDate.now().plusDays(cutoffDays))
                && availableSeats != null
                && availableSeats > 0;
    }

    // Giữ chỗ khi đặt tour: trừ số chỗ còn trống, ném lỗi nếu không đủ.
    public void holdSeats(int seats) {
        if (!hasEnoughSeats(seats)) {
            throw new IllegalStateException(
                    "Không đủ chỗ cho lịch khởi hành id=" + id
                            + " (còn " + availableSeats + ", cần " + seats + ")");
        }
        availableSeats -= seats;
    }

    // Trả lại chỗ khi huỷ đơn, không vượt quá tổng số chỗ.
    public void releaseSeats(int seats) {
        availableSeats = Math.min(totalSeats, availableSeats + seats);
    }

    public int getBookedSeats() {
        return totalSeats - availableSeats;
    }

    // Lịch này có áp luật ngưỡng tối thiểu (gom khách) không.
    public boolean hasThreshold() {
        return minParticipants != null;
    }

    // Hạn chốt gom khách = ngày khởi hành trừ số ngày cấu hình; nhận đặt đến hết ngày này.
    public LocalDate guaranteeDeadline(int daysBefore) {
        return departureDate == null ? null : departureDate.minusDays(daysBefore);
    }

    // Đang gom khách mà đã qua hạn chốt (chưa chắc đã được bộ hẹn giờ xử lý).
    public boolean isGatheringPastDeadline(int daysBefore) {
        return guaranteeStatus == GuaranteeStatus.GATHERING
                && departureDate != null
                && LocalDate.now().isAfter(departureDate.minusDays(daysBefore));
    }

    // Luật gom khách còn cho đặt không: không ngưỡng, đã chắc chắn, hoặc đang gom và chưa quá hạn chốt.
    public boolean isGuaranteeOpen(int daysBefore) {
        if (!hasThreshold() || guaranteeStatus == null) {
            return true;
        }
        return switch (guaranteeStatus) {
            case GUARANTEED -> true;
            case GATHERING -> !isGatheringPastDeadline(daysBefore);
            case UNDERFILLED -> false;
        };
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TourDeparture other)) return false;
        return tour != null && departureDate != null
                && tour.equals(other.tour) && departureDate.equals(other.departureDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(tour == null ? null : tour.getCode(), departureDate);
    }
}
