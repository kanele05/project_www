package vn.edu.iuh.fit.tourbooking.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Tài liệu OpenAPI (springdoc) mở công khai, chỉ chứa các endpoint REST /api/**; kèm kiểm lỗi thiếu tham số trả 400 JSON.
@SpringBootTest(properties = {"GEMINI_API_KEY=", "AI_ENABLED="})
@AutoConfigureMockMvc
@ActiveProfiles({"dev", "h2"})
class OpenApiDocsTest {

    @Autowired MockMvc mvc;

    // Khách chưa đăng nhập vẫn đọc được /v3/api-docs; có đường dẫn /api/ và không lẫn trang HTML như /admin.
    @Test
    void api_docs_are_public_and_list_only_rest_endpoints() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openapi").exists())
                .andExpect(jsonPath("$.paths['/api/tours/{id}'].get").exists())
                .andExpect(jsonPath("$.paths['/api/admin/tours/{id}'].delete").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError").exists())
                .andExpect(jsonPath("$.paths['/api/tours/{id}'].get.responses['404'].content['application/json'].schema['$ref']")
                        .value("#/components/schemas/ApiError"))
                .andExpect(content().string(containsString("\"/api/")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("\"/admin/"))));
    }

    // Swagger UI cũng công khai: /swagger-ui.html chuyển tới trang index của Swagger UI.
    @Test
    void swagger_ui_is_public() throws Exception {
        mvc.perform(get("/swagger-ui.html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/swagger-ui/index.html"));
    }

    // Thiếu tham số bắt buộc ở /api/** là lỗi của người gọi: 400 với ApiError, không phải 500.
    @Test
    void missing_required_parameter_returns_400_json() throws Exception {
        mvc.perform(get("/api/users/email-available"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("error.api.missingParameter"));
    }
}
