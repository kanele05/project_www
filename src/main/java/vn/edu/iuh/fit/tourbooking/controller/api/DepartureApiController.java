package vn.edu.iuh.fit.tourbooking.controller.api;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import vn.edu.iuh.fit.tourbooking.dto.view.GuaranteeView;
import vn.edu.iuh.fit.tourbooking.service.DepartureGuaranteeService;
import vn.edu.iuh.fit.tourbooking.service.GuaranteeStreamService;

@RestController
@RequestMapping("/api/departures")
@RequiredArgsConstructor
// REST công khai: tiến độ gom khách (ngưỡng, số đã đặt, hạn chốt, trạng thái) của một lịch khởi hành, kèm luồng SSE.
public class DepartureApiController {

    private final DepartureGuaranteeService guaranteeService;
    private final GuaranteeStreamService streamService;

    @GetMapping("/{id}/guarantee")
    public GuaranteeView guarantee(@PathVariable Long id) {
        return guaranteeService.view(id);
    }

    // Luồng SSE: gửi ngay một bản "guarantee", sau đó đẩy bản mới mỗi khi số chỗ của lịch đổi.
    @GetMapping("/{id}/guarantee/stream")
    public SseEmitter stream(@PathVariable Long id) {
        return streamService.subscribe(id);
    }
}
