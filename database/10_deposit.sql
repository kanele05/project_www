-- Nâng cấp CSDL ĐÃ CÓ SẴN cho tính năng đặt cọc (SPEC_CHUNG mục 17). Chạy lại nhiều lần vẫn an toàn.
-- Dựng CSDL từ đầu thì không cần file này, vì 02_schema.sql đã có các cột mới. Không dùng CHECK/trigger/procedure.
USE TourBookingDB;

-- Loại khoản thanh toán; dòng cũ mặc định FULL, riêng dòng hoàn tiền đổi thành REFUND ở dưới.
ALTER TABLE payments ADD COLUMN IF NOT EXISTS kind VARCHAR(20) NOT NULL DEFAULT 'FULL';
-- Hạn trả của khoản BALANCE (ngày đi sớm nhất của đơn - 3) và ngày gửi thư nhắc gần nhất.
ALTER TABLE payments ADD COLUMN IF NOT EXISTS due_date DATE NULL;
ALTER TABLE payments ADD COLUMN IF NOT EXISTS last_reminded_on DATE NULL;
-- Mức % cọc chụp lại lúc đặt; NULL = đơn trả đủ một lần.
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS deposit_percent INT NULL;

CREATE INDEX IF NOT EXISTS idx_payments_kind_due ON payments (kind, status, due_date);

UPDATE payments SET kind = 'REFUND' WHERE status = 'REFUNDED' AND kind <> 'REFUND';
