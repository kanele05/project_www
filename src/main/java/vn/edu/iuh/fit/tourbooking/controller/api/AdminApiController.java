package vn.edu.iuh.fit.tourbooking.controller.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.fit.tourbooking.security.CustomUserDetails;
import vn.edu.iuh.fit.tourbooking.service.CategoryService;
import vn.edu.iuh.fit.tourbooking.service.PromotionService;
import vn.edu.iuh.fit.tourbooking.service.TourService;
import vn.edu.iuh.fit.tourbooking.service.UserService;

@RestController
@Tag(name = "Quản trị - xoá dữ liệu", description = "Xoá tour, danh mục, người dùng, mã khuyến mãi (chỉ ADMIN). Bị chặn bởi quy tắc nghiệp vụ thì trả 409 kèm lời giải thích.")
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Slf4j
// REST AJAX cho khu quản trị: các thao tác xoá trả về mã trạng thái HTTP kèm JSON lỗi.
public class AdminApiController {

    private final TourService tourService;
    private final CategoryService categoryService;
    private final UserService userService;
    private final PromotionService promotionService;

    @Operation(summary = "Xoá một tour")
    @ApiResponse(responseCode = "204", description = "Đã xoá")
    @ApiResponse(responseCode = "400", description = "id không phải số")
    @ApiResponse(responseCode = "401", description = "Chưa đăng nhập")
    @ApiResponse(responseCode = "403", description = "Không phải ADMIN hoặc thiếu header X-CSRF-TOKEN")
    @ApiResponse(responseCode = "404", description = "Không có tour này")
    @ApiResponse(responseCode = "409", description = "Tour đã có đơn đặt, đánh giá hoặc liên hệ nên không được xoá")
    @DeleteMapping("/tours/{id}")
    public ResponseEntity<Void> deleteTour(@PathVariable Long id) {
        tourService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Xoá một danh mục")
    @ApiResponse(responseCode = "204", description = "Đã xoá")
    @ApiResponse(responseCode = "401", description = "Chưa đăng nhập")
    @ApiResponse(responseCode = "403", description = "Không phải ADMIN hoặc thiếu header X-CSRF-TOKEN")
    @ApiResponse(responseCode = "404", description = "Không có danh mục này")
    @ApiResponse(responseCode = "409", description = "Danh mục còn tour nên không được xoá")
    @DeleteMapping("/categories/{id}")
    public ResponseEntity<Void> deleteCategory(@PathVariable Long id) {
        categoryService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Xoá một người dùng")
    @ApiResponse(responseCode = "204", description = "Đã xoá")
    @ApiResponse(responseCode = "401", description = "Chưa đăng nhập")
    @ApiResponse(responseCode = "403", description = "Không phải ADMIN hoặc thiếu header X-CSRF-TOKEN")
    @ApiResponse(responseCode = "404", description = "Không có người dùng này")
    @ApiResponse(responseCode = "409", description = "Tự xoá chính mình, xoá admin cuối cùng, hoặc người dùng đã có dữ liệu liên quan")
    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id,
                                           @AuthenticationPrincipal CustomUserDetails principal) {
        userService.delete(id, principal.getId());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Xoá một mã khuyến mãi")
    @ApiResponse(responseCode = "204", description = "Đã xoá")
    @ApiResponse(responseCode = "401", description = "Chưa đăng nhập")
    @ApiResponse(responseCode = "403", description = "Không phải ADMIN hoặc thiếu header X-CSRF-TOKEN")
    @ApiResponse(responseCode = "404", description = "Không có mã này")
    @ApiResponse(responseCode = "409", description = "Mã đã được dùng trong đơn nên không được xoá")
    @DeleteMapping("/promotions/{id}")
    public ResponseEntity<Void> deletePromotion(@PathVariable Long id) {
        promotionService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
