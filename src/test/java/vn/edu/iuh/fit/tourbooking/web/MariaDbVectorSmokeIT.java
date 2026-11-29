package vn.edu.iuh.fit.tourbooking.web;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import vn.edu.iuh.fit.tourbooking.ai.MariaDbTourVectorStore;
import vn.edu.iuh.fit.tourbooking.ai.TourVectorService;
import vn.edu.iuh.fit.tourbooking.ai.TourVectorStore;
import vn.edu.iuh.fit.tourbooking.entity.User;
import vn.edu.iuh.fit.tourbooking.repository.UserRepository;
import vn.edu.iuh.fit.tourbooking.security.CustomUserDetails;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Chạy cả ứng dụng thật trên MariaDB THẬT với kho vector là bảng MariaDB (256 chiều, máy chủ Gemini giả); bị bỏ qua nếu không đặt VECTOR_IT=true.
@EnabledIfEnvironmentVariable(named = "VECTOR_IT", matches = "true")
@SpringBootTest
@AutoConfigureMockMvc
class MariaDbVectorSmokeIT {

    static final String TABLE = "vector_store_it256";
    static final FakeGeminiServer FAKE = new FakeGeminiServer();
    static JdbcTemplate jdbc;

    static {
        if ("true".equals(System.getenv("VECTOR_IT"))) {
            try {
                FAKE.start();
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            var ds = new DriverManagerDataSource(
                    System.getenv().getOrDefault("VECTOR_IT_DB_URL", "jdbc:mariadb://localhost:3306/TourBookingDB"),
                    System.getenv().getOrDefault("VECTOR_IT_DB_USER", "tourapp"), System.getenv("VECTOR_IT_DB_PASSWORD"));
            jdbc = new JdbcTemplate(ds);
            jdbc.execute("DROP TABLE IF EXISTS " + TABLE);
            jdbc.execute("CREATE TABLE " + TABLE + " (id UUID NOT NULL DEFAULT uuid(), content TEXT NULL, metadata LONGTEXT NULL, "
                    + "embedding VECTOR(256) NOT NULL, CONSTRAINT pk_" + TABLE + " PRIMARY KEY (id), "
                    + "VECTOR INDEX idx_" + TABLE + " (embedding) DISTANCE=cosine) ENGINE=InnoDB");
            System.setProperty("GEMINI_API_KEY", "AIza-fake-key");
            System.setProperty("AI_BASE_URL", FAKE.baseUrl());
            System.setProperty("AI_EMBEDDING_MIN_INTERVAL_MS", "0");
            System.setProperty("AI_SIMILARITY_THRESHOLD", "0.05");
            System.setProperty("AI_EMBEDDING_DIMENSIONS", "256");
            System.setProperty("app.ai.vector-store", "mariadb");
            System.setProperty("app.ai.vector-table", TABLE);
        }
    }

    @AfterAll
    static void stop() {
        FAKE.stop();
        jdbc.execute("DROP TABLE IF EXISTS " + TABLE);
        for (String key : new String[]{"GEMINI_API_KEY", "AI_BASE_URL", "AI_EMBEDDING_MIN_INTERVAL_MS", "AI_SIMILARITY_THRESHOLD",
                "AI_EMBEDDING_DIMENSIONS", "app.ai.vector-store", "app.ai.vector-table"}) {
            System.clearProperty(key);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired TourVectorService vectorService;
    @Autowired TourVectorStore vectorStore;
    @Autowired UserRepository users;

    private long rows() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + TABLE, Long.class);
    }

    @Test
    void whole_ai_flow_runs_on_the_mariadb_vector_table() throws Exception {
        assertThat(vectorStore).isInstanceOf(MariaDbTourVectorStore.class);
        for (int i = 0; i < 100 && rows() < 20; i++) {
            Thread.sleep(100);
        }
        long tours = jdbc.queryForObject("SELECT COUNT(*) FROM tours WHERE active = 1", Long.class);
        assertThat(rows()).as("khởi động thấy bảng rỗng thì lập chỉ mục mọi tour đang bán").isEqualTo(tours).isGreaterThanOrEqualTo(20);
        assertThat(vectorService.status().indexedCount()).isEqualTo((int) tours);

        String json = mvc.perform(get("/api/tours/semantic").param("q", "núi rừng săn mây"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(json).contains("\"mode\":\"SEMANTIC\"").contains("Sa Pa");

        String search = mvc.perform(get("/tours").param("q", "biển đảo lặn san hô dưới 5 triệu").param("ai", "true"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(search).contains("</html>").contains("xếp theo độ phù hợp").contains("Nha Trang").doesNotContain("Phú Quốc - Đảo Ngọc");

        String detail = mvc.perform(get("/tours/6")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(detail).contains("</html>").contains("id=\"similar-tours\"").contains("do AI so sánh ý nghĩa");

        // Chatbot RAG: QuestionAnswerAdvisor tìm trong bảng MariaDB.
        MockHttpSession chat = new MockHttpSession();
        String reply = mvc.perform(post("/api/chat").session(chat).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Có tour biển nào dưới 6 triệu?\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(reply).contains("Nha Trang");

        // Quản trị: trang AI + nút lập chỉ mục lại (xoá sạch rồi nhúng lại) giữ nguyên số dòng.
        User admin = users.findByEmail("admin@tourbooking.vn").orElseThrow();
        String page = mvc.perform(get("/admin/ai").with(user(new CustomUserDetails(admin))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(page).contains("</html>").contains("Đang bật");
        String oldIds = String.join(",", jdbc.queryForList("SELECT id FROM " + TABLE + " ORDER BY id", String.class));
        mvc.perform(post("/admin/ai/reindex").with(csrf()).with(user(new CustomUserDetails(admin))))
                .andExpect(status().is3xxRedirection());
        assertThat(rows()).isEqualTo(tours);
        assertThat(String.join(",", jdbc.queryForList("SELECT id FROM " + TABLE + " ORDER BY id", String.class)))
                .as("mã tài liệu xác định nên lập lại cho đúng các dòng cũ").isEqualTo(oldIds);
    }
}
