package vn.edu.iuh.fit.tourbooking.controller.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.fit.tourbooking.dto.view.CategoryDto;
import vn.edu.iuh.fit.tourbooking.mapper.CategoryMapper;
import vn.edu.iuh.fit.tourbooking.service.CategoryService;

import java.util.List;

@RestController
@Tag(name = "Danh mục", description = "Danh mục tour đang bật.")
@RequestMapping("/api/categories")
@RequiredArgsConstructor
// REST: danh sách danh mục đang bật, dùng cho các ô chọn động.
public class CategoryApiController {

    private final CategoryService categoryService;
    private final CategoryMapper categoryMapper;

    @Operation(summary = "Danh sách danh mục đang bật")
    @ApiResponse(responseCode = "200", description = "Thành công")
    @GetMapping
    public List<CategoryDto> list() {
        return categoryService.findActiveCategories().stream()
                .map(categoryMapper::toDto)
                .toList();
    }
}
