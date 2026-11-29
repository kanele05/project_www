package vn.edu.iuh.fit.tourbooking.controller.api;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.fit.tourbooking.dto.view.GuaranteeView;
import vn.edu.iuh.fit.tourbooking.service.DepartureGuaranteeService;

@RestController
@RequestMapping("/api/departures")
@RequiredArgsConstructor
// REST công khai: tiến độ gom khách (ngưỡng, số đã đặt, hạn chốt, trạng thái) của một lịch khởi hành.
public class DepartureApiController {

    private final DepartureGuaranteeService guaranteeService;

    @GetMapping("/{id}/guarantee")
    public GuaranteeView guarantee(@PathVariable Long id) {
        return guaranteeService.view(id);
    }
}
