package vn.edu.iuh.fit.tourbooking.config;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import vn.edu.iuh.fit.tourbooking.dto.ApiError;

@Configuration
// Khai thông tin chung của tài liệu OpenAPI (Swagger UI ở /swagger-ui.html) và gắn khuôn ApiError cho mọi phản hồi lỗi.
public class OpenApiConfig {

    static final String SESSION_SCHEME = "session";
    static final String CSRF_SCHEME = "csrf";

    // Thông tin tài liệu + hai cách xác thực mà /api/** thực sự dùng: cookie phiên JSESSIONID và header CSRF cho POST/PUT/DELETE.
    @Bean
    public OpenAPI tourBookingOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TourBooking REST API")
                        .version("1.0.0")
                        .description("""
                                Các endpoint REST (/api/**) mà giao diện TourBooking gọi bằng AJAX.

                                **Xác thực:** dùng phiên đăng nhập của trang web (cookie `JSESSIONID`), không có token riêng. \
                                Đăng nhập ở `/login` trong cùng trình duyệt rồi quay lại trang này là gọi được các API cần quyền.

                                **CSRF:** mọi yêu cầu POST/PUT/DELETE phải gửi header `X-CSRF-TOKEN` \
                                (lấy từ thẻ `<meta name="_csrf">` của bất kỳ trang HTML nào); thiếu header sẽ bị 403.

                                **Lỗi:** mọi phản hồi lỗi đều là JSON `ApiError` (status, code, message, path, fieldErrors)."""))
                .components(new Components()
                        .addSecuritySchemes(SESSION_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE)
                                .name("JSESSIONID")
                                .description("Cookie phiên sau khi đăng nhập ở /login"))
                        .addSecuritySchemes(CSRF_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER)
                                .name("X-CSRF-TOKEN")
                                .description("Mã CSRF lấy từ <meta name=\"_csrf\"> của trang HTML")))
                .addSecurityItem(new SecurityRequirement().addList(SESSION_SCHEME).addList(CSRF_SCHEME));
    }

    // Mọi phản hồi 4xx/5xx đều dùng schema ApiError (springdoc mặc định gắn nhầm kiểu trả về của hàm cho cả mã lỗi).
    @Bean
    public OpenApiCustomizer apiErrorResponsesCustomizer() {
        return openApi -> {
            ModelConverters.getInstance().read(ApiError.class).forEach(openApi.getComponents()::addSchemas);
            Schema<?> errorRef = new Schema<>().$ref("#/components/schemas/ApiError");

            openApi.getPaths().values().forEach(path -> path.readOperations().forEach(op -> {
                if (op.getResponses() == null) {
                    return;
                }
                op.getResponses().forEach((code, response) -> {
                    if (code.startsWith("4") || code.startsWith("5")) {
                        response.setContent(new Content().addMediaType("application/json",
                                new MediaType().schema(errorRef)));
                    }
                });
            }));
        };
    }
}
