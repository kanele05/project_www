package vn.edu.iuh.fit.tourbooking.ai;

import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;

import java.util.List;
import java.util.Set;

// Kho vector của tour: VectorStore chuẩn của Spring AI cộng thêm các thao tác quản lý (liệt kê id, xoá sạch, thay toàn bộ, kiểm tra bảng).
public interface TourVectorStore extends VectorStore {

    Set<String> ids();

    int size();

    void clearAll();

    // Thay toàn bộ nội dung bằng danh sách mới và trả về số tài liệu cũ đã bị gỡ.
    int replaceAll(List<Document> documents);

    // Mô tả vấn đề của nơi lưu (thiếu bảng, sai số chiều) hoặc null nếu ổn; expectedDimensions null = không biết.
    default String schemaProblem(Integer expectedDimensions) {
        return null;
    }
}
