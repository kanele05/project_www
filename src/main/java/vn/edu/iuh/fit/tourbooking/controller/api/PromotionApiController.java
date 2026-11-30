package vn.edu.iuh.fit.tourbooking.controller.api;

import jakarta.servlet.http.HttpSession;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.fit.tourbooking.security.CustomUserDetails;
import vn.edu.iuh.fit.tourbooking.service.CartService;
import vn.edu.iuh.fit.tourbooking.service.PromotionService;
import vn.edu.iuh.fit.tourbooking.session.Cart;

import java.math.BigDecimal;

@RestController
@Tag(name = "Khuyến mãi", description = "Kiểm mã khuyến mãi theo giỏ hàng hiện tại (cần đăng nhập).")
@RequestMapping("/api/promotions")
@RequiredArgsConstructor
// REST AJAX: kiểm mã khuyến mãi ngay tại trang giỏ hàng/checkout trước khi đặt tour.
public class PromotionApiController {

    private final PromotionService promotionService;
    private final CartService cartService;

    public record CouponResult(String code, String name,
                               BigDecimal discount,
                               BigDecimal totalBefore,
                               BigDecimal totalAfter) {
    }

    @Operation(summary = "Kiểm một mã khuyến mãi")
    @ApiResponse(responseCode = "200", description = "Mã dùng được, trả số tiền giảm")
    @ApiResponse(responseCode = "400", description = "Thiếu tham số code")
    @ApiResponse(responseCode = "401", description = "Chưa đăng nhập")
    @ApiResponse(responseCode = "409", description = "Mã không tồn tại, hết hạn, hết lượt hoặc đơn chưa đủ giá trị tối thiểu")
    @GetMapping("/check")
    public CouponResult check(@RequestParam String code,
                              @AuthenticationPrincipal CustomUserDetails principal,
                              HttpSession session) {
        Cart cart = cartService.getCart(session);
        BigDecimal before = cart.getTotalAmount();
        Long userId = principal == null ? null : principal.getId();

        PromotionService.CouponCheck result = promotionService.check(code, userId, before);
        BigDecimal discount = result.discount();

        return new CouponResult(result.getCode(), result.getName(),
                discount, before, before.subtract(discount));
    }
}
