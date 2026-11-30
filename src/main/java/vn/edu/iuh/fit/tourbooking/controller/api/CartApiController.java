package vn.edu.iuh.fit.tourbooking.controller.api;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.fit.tourbooking.dto.form.CartItemRequest;
import vn.edu.iuh.fit.tourbooking.dto.form.CartQuantityRequest;
import vn.edu.iuh.fit.tourbooking.dto.view.CartDto;
import vn.edu.iuh.fit.tourbooking.exception.BusinessRuleException;
import vn.edu.iuh.fit.tourbooking.mapper.CartMapper;
import vn.edu.iuh.fit.tourbooking.security.CustomUserDetails;
import vn.edu.iuh.fit.tourbooking.service.CartService;
import vn.edu.iuh.fit.tourbooking.service.TrackingService;
import vn.edu.iuh.fit.tourbooking.session.CartItem;
import vn.edu.iuh.fit.tourbooking.util.MessageHelper;

@RestController
@Tag(name = "Giỏ hàng", description = "Giỏ hàng nằm trong phiên (session) của khách, không cần đăng nhập.")
@RequestMapping("/api/cart")
@RequiredArgsConstructor
// REST AJAX cho giỏ hàng: thêm/sửa/xoá dòng, luôn thao tác trên giỏ nằm trong Session.
public class CartApiController {

    private final CartService cartService;
    private final CartMapper cartMapper;
    private final MessageHelper messages;
    private final TrackingService trackingService;

    @Operation(summary = "Xem giỏ hàng hiện tại")
    @ApiResponse(responseCode = "200", description = "Thành công")
    @GetMapping
    public CartDto view(HttpSession session) {
        return cartMapper.toDto(cartService.getCart(session));
    }

    @Operation(summary = "Thêm tour vào giỏ", description = "Gửi departureId (một lịch cụ thể) hoặc tourId (lấy lịch gần nhất còn chỗ).")
    @ApiResponse(responseCode = "200", description = "Đã thêm, trả giỏ mới kèm thông báo")
    @ApiResponse(responseCode = "400", description = "Dữ liệu gửi lên không hợp lệ")
    @ApiResponse(responseCode = "403", description = "Thiếu hoặc sai header X-CSRF-TOKEN")
    @ApiResponse(responseCode = "409", description = "Tour/lịch không tồn tại, hết chỗ hoặc vượt số khách cho phép")
    @PostMapping("/items")
    public CartDto add(@Valid @RequestBody CartItemRequest request, HttpSession session,
                       @AuthenticationPrincipal CustomUserDetails principal) {
        CartItem item = request.getDepartureId() != null
                ? cartService.addByDeparture(session, request.getDepartureId(),
                        request.getNumAdults(), request.getNumChildren())
                : cartService.addByTour(session, requireTourId(request),
                        request.getNumAdults(), request.getNumChildren());

        trackingService.recordAddToCart(session.getId(), principal == null ? null : principal.getId(),
                item.getTourId(), item.getDepartureId());

        return cartMapper.toDto(cartService.getCart(session))
                .withMessage(messages.get("cart.added", item.getTourName()));
    }

    @Operation(summary = "Sửa số khách của một dòng")
    @ApiResponse(responseCode = "200", description = "Đã sửa; đặt cả hai số về 0 là xoá dòng")
    @ApiResponse(responseCode = "400", description = "Dữ liệu gửi lên không hợp lệ")
    @ApiResponse(responseCode = "403", description = "Thiếu hoặc sai header X-CSRF-TOKEN")
    @ApiResponse(responseCode = "409", description = "Dòng không có trong giỏ hoặc số khách không hợp lệ")
    @PutMapping("/items/{departureId}")
    public CartDto update(@PathVariable Long departureId,
                          @Valid @RequestBody CartQuantityRequest request,
                          HttpSession session) {
        boolean removed = cartService.updateQuantity(session, departureId,
                request.getNumAdults(), request.getNumChildren());

        return cartMapper.toDto(cartService.getCart(session))
                .withMessage(messages.get(removed ? "cart.removedByZero" : "cart.updated"));
    }

    @Operation(summary = "Xoá một dòng khỏi giỏ")
    @ApiResponse(responseCode = "200", description = "Đã xoá (không có dòng đó cũng trả 200)")
    @ApiResponse(responseCode = "400", description = "departureId không phải số")
    @ApiResponse(responseCode = "403", description = "Thiếu hoặc sai header X-CSRF-TOKEN")
    @DeleteMapping("/items/{departureId}")
    public CartDto remove(@PathVariable Long departureId, HttpSession session) {
        cartService.remove(session, departureId);
        return cartMapper.toDto(cartService.getCart(session))
                .withMessage(messages.get("cart.removed"));
    }

    @Operation(summary = "Xoá hết giỏ")
    @ApiResponse(responseCode = "200", description = "Đã xoá hết")
    @ApiResponse(responseCode = "403", description = "Thiếu hoặc sai header X-CSRF-TOKEN")
    @DeleteMapping
    public CartDto clear(HttpSession session) {
        cartService.clear(session);
        return cartMapper.toDto(cartService.getCart(session))
                .withMessage(messages.get("cart.cleared"));
    }

    private Long requireTourId(CartItemRequest request) {
        if (request.getTourId() == null) {
            throw new BusinessRuleException("error.cart.missingTarget");
        }
        return request.getTourId();
    }
}
