package vn.edu.iuh.fit.tourbooking.service;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import vn.edu.iuh.fit.tourbooking.repository.BookingRepository;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// Công tắc app.scheduler.auto-run: tắt thì lượt chạy định kỳ bỏ qua, nhưng nút "Chạy kiểm tra ngay" (runNow) vẫn chạy.
class SchedulerAutoRunTest {

    @Test
    void guarantee_scheduler_skips_timer_runs_when_auto_run_is_off_but_button_still_works() {
        DepartureGuaranteeService guarantee = mock(DepartureGuaranteeService.class);
        BookingRepository bookings = mock(BookingRepository.class);
        when(guarantee.findOverdueGatheringIds()).thenReturn(List.of());
        when(bookings.findOpenCodesOnUnderfilledDepartures()).thenReturn(List.of());
        var scheduler = new GuaranteeDeadlineScheduler(guarantee, mock(BookingService.class), bookings);

        ReflectionTestUtils.setField(scheduler, "autoRun", false);
        scheduler.scheduledRun();
        verify(guarantee, never()).findOverdueGatheringIds();

        scheduler.runNow();
        verify(guarantee, times(1)).findOverdueGatheringIds();

        ReflectionTestUtils.setField(scheduler, "autoRun", true);
        scheduler.scheduledRun();
        verify(guarantee, times(2)).findOverdueGatheringIds();
    }

    @Test
    void balance_scheduler_skips_timer_runs_when_auto_run_is_off_but_button_still_works() {
        PaymentService payments = mock(PaymentService.class);
        when(payments.findOverdueBalanceBookingCodes()).thenReturn(List.of());
        var scheduler = new BalanceDueScheduler(payments, mock(BookingService.class));

        ReflectionTestUtils.setField(scheduler, "autoRun", false);
        scheduler.scheduledRun();
        verify(payments, never()).findOverdueBalanceBookingCodes();

        scheduler.runNow();
        verify(payments, times(1)).findOverdueBalanceBookingCodes();

        ReflectionTestUtils.setField(scheduler, "autoRun", true);
        scheduler.scheduledRun();
        verify(payments, times(2)).findOverdueBalanceBookingCodes();
    }
}
