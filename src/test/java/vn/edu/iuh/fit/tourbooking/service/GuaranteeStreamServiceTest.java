package vn.edu.iuh.fit.tourbooking.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.edu.iuh.fit.tourbooking.dto.view.GuaranteeView;
import vn.edu.iuh.fit.tourbooking.entity.GuaranteeStatus;
import vn.edu.iuh.fit.tourbooking.event.DepartureSeatsChangedEvent;
import vn.edu.iuh.fit.tourbooking.exception.RateLimitExceededException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Kiểm thử đơn vị sổ kết nối SSE gom khách: đăng ký, đẩy sau sự kiện, gỡ khi hỏng, giới hạn kết nối.
class GuaranteeStreamServiceTest {

    // Emitter ghi lại số lần gửi (không cần container); có thể giả lập kết nối hỏng.
    static class RecordingEmitter extends SseEmitter {
        final List<Object> sent = new ArrayList<>();
        boolean broken;

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            if (broken) {
                throw new IOException("client gone");
            }
            sent.add(builder.build());
        }
    }

    private static GuaranteeView view(long id, int booked) {
        return new GuaranteeView(id, 1L, true, 10, 20, booked, 10 - booked, booked * 10,
                GuaranteeStatus.GATHERING, null, null, 3, false, true);
    }

    private final DepartureGuaranteeService guarantee = mock(DepartureGuaranteeService.class);
    private final GuaranteeStreamService service = new GuaranteeStreamService(guarantee, Runnable::run);

    @Test
    void event_pushes_fresh_view_to_every_emitter_of_that_departure_only() {
        RecordingEmitter a = new RecordingEmitter();
        RecordingEmitter b = new RecordingEmitter();
        RecordingEmitter other = new RecordingEmitter();
        service.register(1L, a);
        service.register(1L, b);
        service.register(2L, other);
        when(guarantee.view(1L)).thenReturn(view(1L, 7));

        service.onSeatsChanged(new DepartureSeatsChangedEvent(1L));

        assertThat(a.sent).hasSize(1);
        assertThat(b.sent).hasSize(1);
        assertThat(other.sent).isEmpty();
    }

    @Test
    void event_without_watchers_does_not_even_build_a_view() {
        service.onSeatsChanged(new DepartureSeatsChangedEvent(99L));

        org.mockito.Mockito.verifyNoInteractions(guarantee);
    }

    @Test
    void broken_emitter_is_dropped_on_push_and_heartbeat_and_others_keep_working() {
        RecordingEmitter good = new RecordingEmitter();
        RecordingEmitter bad = new RecordingEmitter();
        service.register(1L, good);
        service.register(1L, bad);
        when(guarantee.view(1L)).thenReturn(view(1L, 8));
        bad.broken = true;

        service.onSeatsChanged(new DepartureSeatsChangedEvent(1L));

        assertThat(service.connections(1L)).isEqualTo(1);
        assertThat(good.sent).hasSize(1);

        good.broken = true;
        service.heartbeat();
        assertThat(service.connections(1L)).isZero();
    }

    @Test
    void heartbeat_sends_a_comment_to_live_emitters() {
        RecordingEmitter a = new RecordingEmitter();
        service.register(5L, a);

        service.heartbeat();

        assertThat(a.sent).hasSize(1);
        assertThat(service.connections(5L)).isEqualTo(1);
    }

    @Test
    void subscribe_sends_first_view_and_unknown_departure_registers_nothing() {
        when(guarantee.view(3L)).thenReturn(view(3L, 7));
        when(guarantee.view(404L)).thenThrow(new RuntimeException("not found"));

        SseEmitter emitter = service.subscribe(3L);

        assertThat(emitter).isNotNull();
        assertThat(service.connections(3L)).isEqualTo(1);
        assertThatThrownBy(() -> service.subscribe(404L)).isInstanceOf(RuntimeException.class);
        assertThat(service.connections(404L)).isZero();
    }

    @Test
    void completion_removes_the_emitter_and_per_departure_cap_is_enforced() {
        SseEmitter first = new SseEmitter();
        service.register(7L, first);
        first.complete();
        // complete() trước khi gắn vào request chỉ đánh dấu; gỡ tường minh để mô phỏng callback hoàn tất
        service.remove(7L, first);
        assertThat(service.connections(7L)).isZero();

        AtomicInteger accepted = new AtomicInteger();
        for (int i = 0; i < GuaranteeStreamService.MAX_PER_DEPARTURE + 5; i++) {
            if (service.register(8L, new SseEmitter())) {
                accepted.incrementAndGet();
            }
        }
        assertThat(accepted.get()).isEqualTo(GuaranteeStreamService.MAX_PER_DEPARTURE);

        when(guarantee.view(8L)).thenReturn(view(8L, 1));
        assertThatThrownBy(() -> service.subscribe(8L)).isInstanceOf(RateLimitExceededException.class);
    }
}
