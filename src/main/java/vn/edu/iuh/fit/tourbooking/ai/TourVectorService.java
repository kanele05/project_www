package vn.edu.iuh.fit.tourbooking.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import vn.edu.iuh.fit.tourbooking.config.AiProperties;
import vn.edu.iuh.fit.tourbooking.entity.Tour;
import vn.edu.iuh.fit.tourbooking.exception.AiUnavailableException;
import vn.edu.iuh.fit.tourbooking.repository.TourRepository;

import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@Slf4j
// Chỉ mục vector của tour: nạp, tải lại theo yêu cầu, upsert từng tour, tìm theo ngữ nghĩa và tìm tour tương tự; AI tắt thì mọi truy vấn trả rỗng.
public class TourVectorService {

    public record ScoredTour(long tourId, double score) {
    }

    public record SearchFilter(Long minPrice, Long maxPrice, Long categoryId) {
        public static SearchFilter none() {
            return new SearchFilter(null, null, null);
        }
    }

    public record IndexResult(int indexed, int removed) {
    }

    public record IndexStatus(boolean enabled, boolean available, int indexedCount,
                              LocalDateTime indexedAt, String lastError) {
    }

    record Manifest(String embeddingKey, String indexedAt, int count) {
    }

    private final ObjectProvider<TourVectorStore> storeProvider;
    private final TourRepository tourRepository;
    private final AiProperties properties;
    private final ObjectMapper objectMapper;

    private final Map<Long, List<ScoredTour>> similarCache = new ConcurrentHashMap<>();
    private volatile LocalDateTime indexedAt;
    private volatile String lastError;

    public TourVectorService(ObjectProvider<TourVectorStore> storeProvider, TourRepository tourRepository,
                             AiProperties properties, ObjectMapper objectMapper) {
        this.storeProvider = storeProvider;
        this.tourRepository = tourRepository;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    // Có kho vector để dùng hay không (false khi AI tắt).
    public boolean isAvailable() {
        return storeProvider.getIfAvailable() != null;
    }

    public IndexStatus status() {
        TourVectorStore store = storeProvider.getIfAvailable();
        return new IndexStatus(properties.active(), store != null, countOrZero(store), indexedAt, lastError);
    }

    // Đếm số dòng trong kho; bảng chưa dựng hoặc CSDL lỗi thì coi như 0 (trang trạng thái không được sập).
    private int countOrZero(TourVectorStore store) {
        if (store == null) {
            return 0;
        }
        try {
            return store.size();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    // Lúc khởi động: kho MariaDB đã có dòng thì dùng luôn; kho tệp thì nạp tệp nếu khớp mô hình nhúng; còn lại lập chỉ mục từ CSDL tour.
    public void loadOrIndex() {
        TourVectorStore store = requireStore();
        if (!(store instanceof FileTourVectorStore fileStore)) {
            checkSchema(store);
            int count = store.size();
            if (count > 0) {
                log.info("Kho vector trong MariaDB đã có {} tour - không lập lại chỉ mục.", count);
                return;
            }
            reindexAll();
            return;
        }
        File file = storeFile();
        Manifest manifest = readManifest();
        if (file.isFile() && manifest != null
                && embeddingKey().equals(manifest.embeddingKey())) {
            fileStore.load(file);
            indexedAt = parseTime(manifest.indexedAt());
            if (!store.ids().isEmpty()) {
                log.info("Đã nạp {} tour từ {}", store.ids().size(), file);
                return;
            }
        }
        reindexAll();
    }

    // Lập lại toàn bộ tour đang bán và gỡ các tour đã ngừng bán/bị xoá (kho MariaDB: xoá sạch rồi nhúng lại trong một giao dịch).
    public synchronized IndexResult reindexAll() {
        TourVectorStore store = requireStore();
        checkSchema(store);
        List<Tour> tours = tourRepository.findByActiveTrue();
        List<Document> documents = tours.stream().map(TourDocumentFactory::toDocument).toList();
        try {
            int removed = store.replaceAll(documents);
            similarCache.clear();
            persist(store);
            lastError = null;
            log.info("Đã lập chỉ mục {} tour, gỡ {} tour cũ", documents.size(), removed);
            return new IndexResult(documents.size(), removed);
        } catch (RuntimeException e) {
            lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.error("Lập chỉ mục vector thất bại: {}", lastError);
            throw new AiUnavailableException("error.ai.unavailable", e);
        }
    }

    // Cập nhật một tour (thêm/sửa); tour không còn bán hoặc đã xoá thì gỡ khỏi chỉ mục.
    public synchronized void upsert(Long tourId) {
        TourVectorStore store = storeProvider.getIfAvailable();
        if (store == null) {
            return;
        }
        Tour tour = tourRepository.findWithCategoryById(tourId).orElse(null);
        if (tour == null || !tour.isActive()) {
            remove(tourId);
            return;
        }
        store.add(List.of(TourDocumentFactory.toDocument(tour)));
        similarCache.clear();
        persist(store);
    }

    public synchronized void remove(Long tourId) {
        TourVectorStore store = storeProvider.getIfAvailable();
        if (store == null) {
            return;
        }
        store.delete(List.of(TourDocumentFactory.documentId(tourId)));
        similarCache.clear();
        persist(store);
    }

    // Tìm tour theo ngữ nghĩa: topK, ngưỡng giống nhau và bộ lọc metadata (giá, danh mục) dựng bằng FilterExpressionBuilder.
    public List<ScoredTour> search(String query, SearchFilter filter, int topK) {
        TourVectorStore store = requireStore();
        SearchRequest.Builder request = SearchRequest.builder()
                .query(query)
                .topK(topK)
                .similarityThreshold(properties.similarityThreshold());
        FilterExpressionBuilder.Op op = buildFilter(filter, null);
        if (op != null) {
            request.filterExpression(op.build());
        }
        return toScored(store.similaritySearch(request.build()));
    }

    // Tour tương tự: lấy mô tả của chính tour làm truy vấn, loại chính nó; kết quả được nhớ đến lần lập chỉ mục sau.
    public List<ScoredTour> similar(Long tourId, int limit) {
        TourVectorStore store = requireStore();
        List<ScoredTour> cached = similarCache.get(tourId);
        if (cached == null) {
            Tour tour = tourRepository.findWithCategoryById(tourId).orElse(null);
            if (tour == null) {
                return List.of();
            }
            SearchRequest request = SearchRequest.builder()
                    .query(TourDocumentFactory.text(tour))
                    .topK(limit + 1)
                    .similarityThreshold(0.0)
                    .filterExpression(buildFilter(SearchFilter.none(), tourId).build())
                    .build();
            cached = toScored(store.similaritySearch(request));
            similarCache.put(tourId, cached);
        }
        return cached.stream().limit(limit).toList();
    }

    // Khoá nhận diện cách nhúng (nhà cung cấp + mô hình + số chiều): đổi một trong ba thì vector cũ không dùng lại được.
    String embeddingKey() {
        return properties.baseUrl() + "|" + properties.embeddingModel() + "|"
                + (properties.embeddingDimensions() == null ? "default" : properties.embeddingDimensions());
    }

    static FilterExpressionBuilder.Op buildFilter(SearchFilter filter, Long excludeTourId) {
        FilterExpressionBuilder b = new FilterExpressionBuilder();
        List<FilterExpressionBuilder.Op> ops = new ArrayList<>();
        if (filter.minPrice() != null) {
            ops.add(b.gte("price", filter.minPrice()));
        }
        if (filter.maxPrice() != null) {
            ops.add(b.lte("price", filter.maxPrice()));
        }
        if (filter.categoryId() != null) {
            ops.add(b.eq("categoryId", filter.categoryId()));
        }
        if (excludeTourId != null) {
            ops.add(b.ne("tourId", excludeTourId));
        }
        return ops.stream().reduce(b::and).orElse(null);
    }

    private List<ScoredTour> toScored(List<Document> documents) {
        return documents.stream()
                .filter(d -> d.getMetadata().get("tourId") instanceof Number)
                .map(d -> new ScoredTour(((Number) d.getMetadata().get("tourId")).longValue(),
                        d.getScore() == null ? 0.0 : d.getScore()))
                .toList();
    }

    private TourVectorStore requireStore() {
        TourVectorStore store = storeProvider.getIfAvailable();
        if (store == null) {
            throw new AiUnavailableException("error.ai.disabled");
        }
        return store;
    }

    private File storeFile() {
        return new File(properties.vectorStorePath());
    }

    private File manifestFile() {
        return new File(properties.vectorStorePath() + ".meta.json");
    }

    // Kho tệp: ghi tệp + tệp khoá nhúng; kho MariaDB đã ghi ngay trong CSDL nên chỉ cập nhật thời điểm lập chỉ mục.
    private void persist(TourVectorStore store) {
        indexedAt = LocalDateTime.now();
        if (!(store instanceof FileTourVectorStore fileStore)) {
            return;
        }
        try {
            File file = storeFile();
            if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            fileStore.save(file);
            objectMapper.writeValue(manifestFile(), new Manifest(
                    embeddingKey(), indexedAt.toString(), store.size()));
        } catch (IOException e) {
            log.warn("Không lưu được chỉ mục vector ra tệp: {}", e.getMessage());
        }
    }

    // Bảng thiếu hoặc lệch số chiều thì ghi lỗi rõ ràng (kèm cách sửa) và dừng - ứng dụng không tự chạy DDL lúc chạy.
    private void checkSchema(TourVectorStore store) {
        String problem = store.schemaProblem(properties.embeddingDimensions());
        if (problem != null) {
            lastError = problem;
            log.error("Kho vector MariaDB không dùng được: {}", problem);
            throw new AiUnavailableException("error.ai.unavailable");
        }
    }

    private Manifest readManifest() {
        File file = manifestFile();
        if (!file.isFile()) {
            return null;
        }
        try {
            return objectMapper.readValue(file, Manifest.class);
        } catch (IOException e) {
            return null;
        }
    }

    private LocalDateTime parseTime(String text) {
        try {
            return text == null ? null : LocalDateTime.parse(text);
        } catch (RuntimeException e) {
            return null;
        }
    }
}
