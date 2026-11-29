package vn.edu.iuh.fit.tourbooking.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.edu.iuh.fit.tourbooking.event.DepartureSeatsChangedEvent;
import vn.edu.iuh.fit.tourbooking.service.GuaranteeStreamService;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Endpoint SSE gom khách trên ứng dụng thật + H2: mở luồng không cần đăng nhập, nhận bản đầu, nhận bản đẩy sau sự kiện, 404 khi không có lịch.
@SpringBootTest(properties = {"GEMINI_API_KEY=", "AI_ENABLED="})
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "h2"})
class GuaranteeStreamTest {

    @Autowired MockMvc mvc;
    @Autowired GuaranteeStreamService streamService;
    @Autowired ApplicationEventPublisher publisher;

    @Test
    void stream_starts_async_for_anonymous_user_sends_first_event_and_pushes_after_event() throws Exception {
        MvcResult result = mvc.perform(get("/api/departures/{id}/guarantee/stream", 1L))
                .andExpect(request().asyncStarted())
                .andReturn();

        assertThat(result.getResponse().getContentType()).startsWith("text/event-stream");
        assertThat(result.getResponse().getContentAsString())
                .contains("event:guarantee").contains("\"departureId\":1");
        assertThat(streamService.connections(1L)).isEqualTo(1);

        publisher.publishEvent(new DepartureSeatsChangedEvent(1L));
        await().atMost(java.time.Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(result.getResponse().getContentAsString().split("event:guarantee", -1).length - 1)
                        .isGreaterThanOrEqualTo(2));
    }

    @Test
    void stream_of_unknown_departure_is_404_and_registers_nothing() throws Exception {
        mvc.perform(get("/api/departures/{id}/guarantee/stream", 987654321L)).andExpect(status().isNotFound());
        assertThat(streamService.connections(987654321L)).isZero();
    }
}
