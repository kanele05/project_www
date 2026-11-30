package vn.edu.iuh.fit.tourbooking.controller.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.edu.iuh.fit.tourbooking.dto.view.RevenuePointDto;
import vn.edu.iuh.fit.tourbooking.service.StatisticsService;

import java.util.List;

@RestController
@Tag(name = "Quản trị - thống kê", description = "Số liệu vẽ biểu đồ ở trang chủ khu quản trị (chỉ ADMIN).")
@RequestMapping("/api/admin/stats")
@RequiredArgsConstructor
// REST AJAX: dữ liệu vẽ biểu đồ doanh thu trên trang chủ khu quản trị.
public class AdminStatsApiController {

    private static final int DEFAULT_TOP_TOURS = 5;

    private final StatisticsService statisticsService;

    @Operation(summary = "Số liệu tổng quan")
    @ApiResponse(responseCode = "200", description = "Thành công")
    @ApiResponse(responseCode = "401", description = "Chưa đăng nhập")
    @ApiResponse(responseCode = "403", description = "Không phải ADMIN")
    @GetMapping("/overview")
    public StatisticsService.Overview overview() {
        return statisticsService.overview();
    }

    @Operation(summary = "Doanh thu theo tháng")
    @ApiResponse(responseCode = "200", description = "Thành công")
    @ApiResponse(responseCode = "401", description = "Chưa đăng nhập")
    @ApiResponse(responseCode = "403", description = "Không phải ADMIN")
    @GetMapping("/revenue")
    public List<RevenuePointDto> revenue() {
        return statisticsService.revenueByMonth().stream()
                .map(row -> new RevenuePointDto(row.label(), row.year(), row.month(),
                        row.amount(), row.percentOfMax()))
                .toList();
    }

    @Operation(summary = "Các tour bán chạy nhất")
    @ApiResponse(responseCode = "200", description = "Thành công; limit được ép vào khoảng 1-20")
    @ApiResponse(responseCode = "400", description = "limit không phải số")
    @ApiResponse(responseCode = "401", description = "Chưa đăng nhập")
    @ApiResponse(responseCode = "403", description = "Không phải ADMIN")
    @GetMapping("/top-tours")
    public List<StatisticsService.TopTour> topTours(
            @RequestParam(defaultValue = "" + DEFAULT_TOP_TOURS) int limit) {
        return statisticsService.topSellingTours(Math.clamp(limit, 1, 20));
    }
}
