-- Thêm 2 cột gom khách (tour chắc chắn khởi hành) vào bảng tour_departures của CSDL ĐÃ CÓ SẴN. Chạy lại nhiều lần vẫn an toàn.
-- NULL ở cả hai cột nghĩa là lịch khởi hành chạy như cũ, không áp luật ngưỡng tối thiểu.
-- Dựng CSDL từ đầu thì không cần file này, vì 02_schema.sql đã có hai cột.
USE TourBookingDB;

ALTER TABLE tour_departures ADD COLUMN IF NOT EXISTS min_participants INT NULL;
ALTER TABLE tour_departures ADD COLUMN IF NOT EXISTS guarantee_status VARCHAR(20) NULL;
