package vn.edu.iuh.fit.tourbooking.controller.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Lịch khởi hành", description = "Tiến độ gom khách của một lịch khởi hành.")
@RequestMapping("/api/departures")
@RequiredArgsConstructor
// REST công khai: tiến độ gom khách (ngưỡng, số đã đặt, hạn chốt, trạng thái) của một lịch khởi hành, kèm luồng SSE.
public class DepartureApiController {

    private final DepartureGuaranteeService guaranteeService;
    private final GuaranteeStreamService streamService;

    @Operation(summary = "Tiến độ gom khách của một lịch")
    @ApiResponse(responseCode = "200", description = "Thành công")
    @ApiResponse(responseCode = "400", description = "id không phải số")
    @ApiResponse(responseCode = "404", description = "Không có lịch này")
    @GetMapping("/{id}/guarantee")
    public GuaranteeView guarantee(@PathVariable Long id) {
        return guaranteeService.view(id);
    }

    // Luồng SSE: gửi ngay một bản "guarantee", sau đó đẩy bản mới mỗi khi số chỗ của lịch đổi.
    @Operation(summary = "Luồng SSE tiến độ gom khách", description = "Server-Sent Events: gửi ngay một sự kiện guarantee, sau đó đẩy bản mới mỗi khi số chỗ đổi. Kết nối giữ mở nên không chạy được trong Newman.")
    @ApiResponse(responseCode = "200", description = "Luồng sự kiện", content = @Content(mediaType = "text/event-stream"))
    @ApiResponse(responseCode = "404", description = "Không có lịch này")
    @ApiResponse(responseCode = "429", description = "Quá nhiều kết nối đang mở tới lịch này")
    @GetMapping("/{id}/guarantee/stream")
    public SseEmitter stream(@PathVariable Long id) {
        return streamService.subscribe(id);
    }
}
