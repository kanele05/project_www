package vn.edu.iuh.fit.tourbooking.controller.admin;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.edu.iuh.fit.tourbooking.service.BalanceDueScheduler;
import vn.edu.iuh.fit.tourbooking.util.MessageHelper;

@Controller
@RequestMapping("/admin/payments")
@RequiredArgsConstructor
// Khu quản trị: nút "Chạy kiểm tra hạn thanh toán ngay" - gọi đúng logic của bộ hẹn giờ hạn trả phần còn lại, dùng khi demo.
public class AdminBalanceController {

    private final BalanceDueScheduler scheduler;
    private final MessageHelper messages;

    @PostMapping("/run-check")
    public String runCheck(@RequestParam(required = false) String returnTo, RedirectAttributes ra) {
        BalanceDueScheduler.RunResult result = scheduler.runNow();
        ra.addFlashAttribute(result.failed() > 0 ? "errorMessage" : "successMessage",
                messages.get("admin.balance.runCheck.done", result.cancelled(), result.reminded(), result.failed()));
        return "bookings".equals(returnTo) ? "redirect:/admin/bookings" : "redirect:/admin";
    }
}
