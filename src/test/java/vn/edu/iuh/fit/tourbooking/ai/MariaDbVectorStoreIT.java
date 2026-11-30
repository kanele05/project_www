package vn.edu.iuh.fit.tourbooking.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import vn.edu.iuh.fit.tourbooking.config.AiProperties;
import vn.edu.iuh.fit.tourbooking.entity.Tour;
import vn.edu.iuh.fit.tourbooking.exception.AiUnavailableException;
import vn.edu.iuh.fit.tourbooking.repository.TourRepository;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// Kiểm thử tích hợp trên MariaDB THẬT (cột VECTOR 3072 chiều + mô hình nhúng giả); bị bỏ qua nếu không đặt VECTOR_IT=true, mật khẩu lấy từ VECTOR_IT_DB_PASSWORD.
@EnabledIfEnvironmentVariable(named = "VECTOR_IT", matches = "true")
class MariaDbVectorStoreIT {

    static final String TABLE = "vector_store_it";
    static final int DIMS = 3072;

    @TempDir
    Path dir;

    private JdbcTemplate jdbc;
    private MariaDbTourVectorStore store;
    private TourRepository tours;
    private TourVectorService service;
    private List<Tour> all;

    // Mô hình nhúng giả đệm số 0 cho đủ 3072 chiều (cosine không đổi); fail > 0 thì lần gọi thứ fail ném lỗi.
    static class PaddedModel implements EmbeddingModel {
        final HashingEmbeddingModel inner = new HashingEmbeddingModel();
        final AtomicInteger calls = new AtomicInteger();
        volatile int failAtCall = -1;

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            if (calls.incrementAndGet() == failAtCall) {
                throw new IllegalStateException("429 giả lập");
            }
            List<Embedding> out = new java.util.ArrayList<>();
            int i = 0;
            for (String text : request.getInstructions()) {
                out.add(new Embedding(Arrays.copyOf(HashingEmbeddingModel.vector(text), DIMS), i++));
            }
            return new EmbeddingResponse(out);
        }

        @Override
        public float[] embed(Document document) {
            return call(new EmbeddingRequest(List.of(document.getText()), null)).getResults().get(0).getOutput();
        }

        @Override
        public int dimensions() {
            return DIMS;
        }
    }

    private PaddedModel model;

    @BeforeEach
    void setUp() {
        String url = System.getenv().getOrDefault("VECTOR_IT_DB_URL", "jdbc:mariadb://localhost:3306/TourBookingDB");
        var ds = new DriverManagerDataSource(url, System.getenv().getOrDefault("VECTOR_IT_DB_USER", "tourapp"),
                System.getenv("VECTOR_IT_DB_PASSWORD"));
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("DROP TABLE IF EXISTS " + TABLE);
        jdbc.execute("CREATE TABLE " + TABLE + " (id UUID NOT NULL DEFAULT uuid(), content TEXT NULL, metadata LONGTEXT NULL, "
                + "embedding VECTOR(" + DIMS + ") NOT NULL, CONSTRAINT pk_" + TABLE + " PRIMARY KEY (id), "
                + "VECTOR INDEX idx_" + TABLE + " (embedding) DISTANCE=cosine) ENGINE=InnoDB");
        model = new PaddedModel();
        store = new MariaDbTourVectorStore(AiTestSupport.provider(JdbcTemplate.class, jdbc),
                AiTestSupport.provider(org.springframework.transaction.PlatformTransactionManager.class,
                        new DataSourceTransactionManager(ds)), model, TABLE, DIMS);
        tours = mock(TourRepository.class);
        all = AiTestSupport.sampleTours();
        when(tours.findByActiveTrue()).thenAnswer(inv -> all);
        for (Tour t : all) {
            when(tours.findWithCategoryById(t.getId())).thenReturn(Optional.of(t));
        }
        var props = new AiProperties(true, "k", "http://localhost:0", "c", "m", null, 0L, "unused", 0.1, 30, 4, 20, 100, 500,
                "mariadb", TABLE);
        service = new TourVectorService(AiTestSupport.provider(TourVectorStore.class, store), tours, props, new ObjectMapper());
    }

    @AfterEach
    void tearDown() {
        jdbc.execute("DROP TABLE IF EXISTS " + TABLE);
    }

    private long rows() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + TABLE, Long.class);
    }

    @Test
    void store_search_filter_similar_upsert_and_remove_work_on_a_real_vector_column() {
        var first = service.reindexAll();
        assertThat(first.indexed()).isEqualTo(5);
        assertThat(rows()).isEqualTo(5);
        assertThat(store.ids()).containsExactlyInAnyOrder(TourDocumentFactory.documentId(1L), TourDocumentFactory.documentId(2L),
                TourDocumentFactory.documentId(3L), TourDocumentFactory.documentId(4L), TourDocumentFactory.documentId(5L));
        // Cột metadata là văn bản chứ không phải JSON có CHECK.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA = DATABASE()",
                Long.class)).isZero();

        // Tìm ngữ nghĩa: biển đảo xếp đầu.
        var sea = service.search("biển đảo lặn san hô", TourVectorService.SearchFilter.none(), 5);
        assertThat(sea).isNotEmpty();
        assertThat(sea.get(0).tourId()).isIn(1L, 2L);
        assertThat(sea.get(0).score()).isBetween(0.0, 1.0);

        // Lọc giá: tối đa 4 triệu loại Phú Quốc (5,99 tr) và Nha Trang (4,59 tr).
        var cheap = service.search("du lịch", new TourVectorService.SearchFilter(null, 4_000_000L, null), 10);
        assertThat(cheap).extracting(TourVectorService.ScoredTour::tourId).isNotEmpty().doesNotContain(1L, 2L, 5L);
        var mid = service.search("du lịch", new TourVectorService.SearchFilter(4_000_000L, 5_000_000L, null), 10);
        assertThat(mid).extracting(TourVectorService.ScoredTour::tourId).containsExactlyInAnyOrder(2L, 5L);
        // Lọc danh mục.
        var mountain = service.search("du lịch", new TourVectorService.SearchFilter(null, null, 2L), 10);
        assertThat(mountain).extracting(TourVectorService.ScoredTour::tourId).containsOnly(3L, 4L, 5L);

        // Tour tương tự loại chính nó.
        var similar = service.similar(3L, 3);
        assertThat(similar).isNotEmpty().extracting(TourVectorService.ScoredTour::tourId).doesNotContain(3L);

        // Upsert ghi đè đúng dòng: vẫn 5 dòng, giá mới có hiệu lực trong bộ lọc.
        all.get(0).setBasePrice(BigDecimal.valueOf(1_500_000));
        service.upsert(1L);
        assertThat(rows()).isEqualTo(5);
        var nowCheap = service.search("du lịch", new TourVectorService.SearchFilter(null, 2_000_000L, null), 10);
        assertThat(nowCheap).extracting(TourVectorService.ScoredTour::tourId).containsExactly(1L);

        // Tour ngừng bán thì bị gỡ.
        all.get(1).setActive(false);
        service.upsert(2L);
        assertThat(rows()).isEqualTo(4);
        service.remove(3L);
        assertThat(rows()).isEqualTo(3);
        assertThat(service.status().indexedCount()).isEqualTo(3);
    }

    @Test
    void reindex_replaces_everything_and_a_failed_reindex_rolls_back_to_the_old_index() {
        service.reindexAll();
        all = all.subList(0, 4);
        var second = service.reindexAll();
        assertThat(second.indexed()).isEqualTo(4);
        assertThat(second.removed()).isEqualTo(1);
        assertThat(rows()).isEqualTo(4);

        // Lỗi nhúng ở tài liệu thứ hai: giao dịch rollback, bảng vẫn còn 4 dòng cũ.
        model.failAtCall = model.calls.get() + 2;
        assertThatThrownBy(service::reindexAll).isInstanceOf(AiUnavailableException.class);
        assertThat(rows()).isEqualTo(4);
        assertThat(service.status().lastError()).contains("429");
    }

    @Test
    void startup_reuses_a_filled_table_and_indexes_an_empty_one() {
        service.loadOrIndex();
        assertThat(rows()).isEqualTo(5);
        int calls = model.calls.get();
        service.loadOrIndex();
        assertThat(model.calls.get()).as("bảng đã có dữ liệu thì không nhúng lại").isEqualTo(calls);
    }

    @Test
    void wrong_dimensions_or_a_missing_table_give_a_clear_instruction() {
        assertThat(store.schemaProblem(null)).isNull();
        assertThat(store.schemaProblem(DIMS)).isNull();
        assertThat(store.schemaProblem(768)).contains("VECTOR(3072)").contains("768").contains("05_upgrade_existing_db.sql");
        jdbc.execute("DROP TABLE " + TABLE);
        assertThat(store.schemaProblem(null)).contains("Chưa có bảng").contains("05_upgrade_existing_db.sql");
        assertThatThrownBy(service::loadOrIndex).isInstanceOf(AiUnavailableException.class);
        assertThat(service.status().lastError()).contains("05_upgrade_existing_db.sql");
    }
}
