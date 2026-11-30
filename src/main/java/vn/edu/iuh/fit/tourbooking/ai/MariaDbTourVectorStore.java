package vn.edu.iuh.fit.tourbooking.ai;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.mariadb.MariaDBVectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

// Kho vector lưu trong MariaDB (cột VECTOR, độ giống cosine) bọc MariaDBVectorStore của Spring AI; bảng do script dựng, JdbcTemplate lấy trễ nên khởi động không đụng CSDL.
public class MariaDbTourVectorStore implements TourVectorStore {

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z0-9_]{1,64}");
    private static final Pattern VECTOR_TYPE = Pattern.compile("vector\\((\\d+)\\)", Pattern.CASE_INSENSITIVE);

    private final ObjectProvider<JdbcTemplate> jdbcProvider;
    private final ObjectProvider<PlatformTransactionManager> txProvider;
    private final EmbeddingModel embeddingModel;
    private final String table;
    private final Integer dimensions;
    private volatile MariaDBVectorStore delegate;

    public MariaDbTourVectorStore(ObjectProvider<JdbcTemplate> jdbcProvider,
                                  ObjectProvider<PlatformTransactionManager> txProvider,
                                  EmbeddingModel embeddingModel, String table, Integer dimensions) {
        if (table == null || !IDENTIFIER.matcher(table).matches()) {
            throw new IllegalArgumentException("Tên bảng vector không hợp lệ: " + table);
        }
        this.jdbcProvider = jdbcProvider;
        this.txProvider = txProvider;
        this.embeddingModel = embeddingModel;
        this.table = table;
        this.dimensions = dimensions;
    }

    private JdbcTemplate jdbc() {
        return jdbcProvider.getObject();
    }

    private MariaDBVectorStore delegate() {
        MariaDBVectorStore d = delegate;
        if (d == null) {
            synchronized (this) {
                if (delegate == null) {
                    var builder = MariaDBVectorStore.builder(jdbc(), embeddingModel)
                            .vectorTableName(table)
                            .initializeSchema(false)
                            .schemaValidation(false);
                    if (dimensions != null) {
                        builder.dimensions(dimensions);
                    }
                    delegate = builder.build();
                }
                d = delegate;
            }
        }
        return d;
    }

    // Nhúng và ghi từng tài liệu một (như kho tệp) để mỗi lần gọi API chỉ một văn bản, qua ThrottledEmbeddingModel.
    @Override
    public void add(List<Document> documents) {
        for (Document document : documents) {
            delegate().add(List.of(document));
        }
    }

    @Override
    public void delete(List<String> idList) {
        delegate().delete(idList);
    }

    @Override
    public void delete(Filter.Expression filterExpression) {
        delegate().delete(filterExpression);
    }

    @Override
    public List<Document> similaritySearch(SearchRequest request) {
        return delegate().similaritySearch(request);
    }

    @Override
    public Set<String> ids() {
        return new HashSet<>(jdbc().queryForList("SELECT id FROM " + table, String.class));
    }

    @Override
    public int size() {
        Integer count = jdbc().queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
        return count == null ? 0 : count;
    }

    @Override
    public void clearAll() {
        jdbc().update("DELETE FROM " + table);
    }

    // Xoá sạch rồi nhúng lại trong MỘT giao dịch: nhúng lỗi giữa chừng thì rollback, chỉ mục cũ còn nguyên.
    @Override
    public int replaceAll(List<Document> documents) {
        int before = size();
        PlatformTransactionManager tm = txProvider.getIfAvailable();
        Runnable work = () -> {
            clearAll();
            add(documents);
        };
        if (tm == null) {
            work.run();
        } else {
            new TransactionTemplate(tm).executeWithoutResult(status -> work.run());
        }
        return Math.max(0, before - documents.size());
    }

    @Override
    public String schemaProblem(Integer expectedDimensions) {
        String columnType;
        try {
            List<String> types = jdbc().queryForList("SELECT COLUMN_TYPE FROM information_schema.COLUMNS "
                    + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = 'embedding'", String.class, table);
            columnType = types.isEmpty() ? null : types.get(0);
        } catch (RuntimeException e) {
            return "Không đọc được cấu trúc bảng " + table + ": " + e.getMessage();
        }
        String fix = " Hãy xoá bảng " + table + " (DROP TABLE) rồi chạy database/05_upgrade_existing_db.sql để tạo lại đúng số chiều, sau đó bấm Lập chỉ mục lại.";
        if (columnType == null) {
            return "Chưa có bảng " + table + " (cột embedding)." + fix;
        }
        var matcher = VECTOR_TYPE.matcher(columnType);
        if (!matcher.matches()) {
            return "Cột " + table + ".embedding không phải kiểu VECTOR (" + columnType + ")." + fix;
        }
        int actual = Integer.parseInt(matcher.group(1));
        if (expectedDimensions != null && expectedDimensions != actual) {
            return "Số chiều lệch: bảng " + table + " là VECTOR(" + actual + ") nhưng cấu hình nhúng là "
                    + expectedDimensions + " chiều." + fix;
        }
        return null;
    }
}
