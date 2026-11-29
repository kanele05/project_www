-- Dựng bảng vector_store (kho vector của AI, kiểu VECTOR) trong CSDL ĐÃ CÓ SẴN, chạy bằng user tourapp. Chạy lại nhiều lần vẫn an toàn.
-- Bảng bị XOÁ rồi tạo lại (đổi số chiều cần vậy); ứng dụng thấy bảng rỗng sẽ tự lập chỉ mục lúc khởi động, hoặc bấm "Lập chỉ mục lại" ở /admin/ai.
-- Đổi mô hình nhúng sang số chiều khác (vd. 768) thì sửa VECTOR(3072) bên dưới và đặt AI_EMBEDDING_DIMENSIONS cùng số đó.
-- metadata là LONGTEXT chứ không phải JSON: kiểu JSON của MariaDB tự sinh ràng buộc CHECK mà đề bài cấm.
USE TourBookingDB;

DROP TABLE IF EXISTS vector_store;

CREATE TABLE vector_store (
    id        UUID         NOT NULL DEFAULT uuid(),
    content   TEXT             NULL,
    metadata  LONGTEXT         NULL,
    embedding VECTOR(3072) NOT NULL,
    CONSTRAINT pk_vector_store PRIMARY KEY (id),
    VECTOR INDEX idx_vector_store_embedding (embedding) DISTANCE=cosine
) ENGINE=InnoDB;

SELECT COLUMN_TYPE AS kieu_cot_embedding FROM information_schema.COLUMNS
 WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'vector_store' AND COLUMN_NAME = 'embedding';
SELECT COUNT(*) AS so_check_constraint FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA = DATABASE();
