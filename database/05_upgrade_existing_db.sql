-- CHỈ dành cho CSDL TourBookingDB đã dựng từ phiên bản cũ mà muốn GIỮ dữ liệu. Dựng mới thì dùng 02_setup.sql, không cần file này.
-- Thêm các bảng/cột của những tính năng làm sau. Chạy bằng tourapp; chạy lại nhiều lần vẫn an toàn (IF NOT EXISTS).
USE TourBookingDB;

-- ====================================================================================================
-- Phần 1. Bảng user_events (ghi hành vi người dùng)
-- ====================================================================================================
CREATE TABLE IF NOT EXISTS user_events (
    id           BIGINT AUTO_INCREMENT NOT NULL,
    event_type   VARCHAR(20)    NOT NULL,
    session_id   VARCHAR(64)    NOT NULL,
    user_id      BIGINT             NULL,
    tour_id      BIGINT             NULL,
    departure_id BIGINT             NULL,
    keyword      VARCHAR(200)       NULL,
    duration_ms  INT                NULL,
    page_url     VARCHAR(255)       NULL,
    occurred_at  DATETIME(6)    NOT NULL,
    CONSTRAINT pk_user_events PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE INDEX IF NOT EXISTS idx_user_events_tour    ON user_events (tour_id, event_type);
CREATE INDEX IF NOT EXISTS idx_user_events_time    ON user_events (occurred_at);
CREATE INDEX IF NOT EXISTS idx_user_events_session ON user_events (session_id);
CREATE INDEX IF NOT EXISTS idx_user_events_user    ON user_events (user_id);

SELECT COUNT(*) AS so_dong_user_events FROM user_events;
SELECT COUNT(*) AS so_check_constraint FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA = DATABASE();

-- ====================================================================================================
-- Phần 2. Gom khách: 2 cột trong tour_departures
-- ====================================================================================================
ALTER TABLE tour_departures ADD COLUMN IF NOT EXISTS min_participants INT NULL;
ALTER TABLE tour_departures ADD COLUMN IF NOT EXISTS guarantee_status VARCHAR(20) NULL;

-- ====================================================================================================
-- Phần 3. Đặt cọc: 3 cột trong payments, 1 cột trong bookings
-- ====================================================================================================
-- Loại khoản thanh toán; dòng cũ mặc định FULL, riêng dòng hoàn tiền đổi thành REFUND ở dưới.
ALTER TABLE payments ADD COLUMN IF NOT EXISTS kind VARCHAR(20) NOT NULL DEFAULT 'FULL';
-- Hạn trả của khoản BALANCE (ngày đi sớm nhất của đơn - 3) và ngày gửi thư nhắc gần nhất.
ALTER TABLE payments ADD COLUMN IF NOT EXISTS due_date DATE NULL;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS last_reminded_on DATE NULL;
-- Mức % cọc chụp lại lúc đặt; NULL = đơn trả đủ một lần.
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS deposit_percent INT NULL;

CREATE INDEX IF NOT EXISTS idx_payments_kind_due ON payments (kind, status, due_date);

UPDATE payments SET kind = 'REFUND' WHERE status = 'REFUNDED' AND kind <> 'REFUND';

-- ====================================================================================================
-- Phần 4. Kho vector của AI (bảng vector_store, kiểu VECTOR)
-- ====================================================================================================
-- Chỉ tạo khi chưa có. Đổi số chiều thì chạy DROP TABLE vector_store; trước, rồi chạy lại phần này;
-- ứng dụng thấy bảng rỗng sẽ tự lập chỉ mục lúc khởi động, hoặc bấm "Lập chỉ mục lại" ở /admin/ai.
-- Đổi mô hình nhúng sang số chiều khác (vd. 768) thì sửa VECTOR(3072) bên dưới và đặt AI_EMBEDDING_DIMENSIONS cùng số đó.
-- metadata là LONGTEXT chứ không phải JSON: kiểu JSON của MariaDB tự sinh ràng buộc CHECK mà đề bài cấm.

CREATE TABLE IF NOT EXISTS vector_store (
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
