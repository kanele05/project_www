package vn.edu.iuh.fit.tourbooking.controller.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.iuh.fit.tourbooking.service.GuaranteeDeadlineScheduler;
import vn.edu.iuh.fit.tourbooking.util.MessageHelper;

@Controller
@RequestMapping("/admin/guarantee")
@RequiredArgsConstructor
// Khu quản trị: nút "Chạy kiểm tra hạn chốt ngay" - gọi đúng logic của bộ hẹn giờ gom khách, dùng khi demo.
public class AdminGuaranteeController {

    private final GuaranteeDeadlineScheduler scheduler;
    private final MessageHelper messages;

    @PostMapping("/run-check")
    public String runCheck(@RequestParam(required = false) Long tourId, RedirectAttributes ra) {
        GuaranteeDeadlineScheduler.RunResult result = scheduler.runNow();
        ra.addFlashAttribute(result.failed() > 0 ? "errorMessage" : "successMessage",
                messages.get("admin.guarantee.runCheck.done",
                        result.departuresClosed(), result.bookingsCancelled(), result.failed()));
        return tourId == null ? "redirect:/admin" : "redirect:/admin/tours/" + tourId + "/departures";
    }
}
