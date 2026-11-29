package vn.edu.iuh.fit.tourbooking.dto.view;

import vn.edu.iuh.fit.tourbooking.entity.GuaranteeStatus;

import java.time.LocalDate;

// Tiến độ gom khách của một lịch khởi hành (minParticipants/status/deadline là null khi lịch không có ngưỡng).
public record GuaranteeView(Long departureId,
                            Long tourId,
                            boolean hasThreshold,
                            Integer minParticipants,
                            int totalSeats,
                            int bookedSeats,
                            int remaining,
                            int percent,
                            GuaranteeStatus status,
                            LocalDate deadline,
                            String deadlineText,
                            long daysToDeadline,
                            boolean deadlinePassed,
                            boolean bookable) {
}
