-- Dữ liệu demo "Đặt cọc" (SPEC_CHUNG mục 17). Chạy lại nhiều lần vẫn đưa CSDL về đúng trạng thái demo:
-- xoá đơn TBDEMODP cũ (kèm khoản thanh toán, khách, chi tiết, lịch sử) rồi tạo lại và trả lại chỗ.
-- Chạy SAU 10_deposit.sql (hoặc 02_schema.sql mới) và SAU 09_demo_guarantee.sql nếu chạy cả hai.
-- Không dùng CHECK/procedure/function/trigger.
--
-- Đơn A TBDEMODP1 (An): lịch A không có ngưỡng gom, còn đủ ngày (>= 12). Đã cọc 30%, phần còn lại hạn = CURDATE()+2
--   -> bộ hẹn giờ gửi thư nhắc ngay khi chạy.
-- Đơn B TBDEMODP2 (Bình): lịch B khác lịch A. Đã cọc 30%, phần còn lại hạn = CURDATE()-1 (đã quá hạn)
--   -> bấm "Chạy kiểm tra hạn thanh toán ngay" sẽ huỷ đơn này và giữ cọc.
-- Cả hai lịch đã kiểm: tồn tại, active = 1, min_participants IS NULL. Muốn đổi thì sửa hai biến dưới đây.
SET @lich_a    = 9;    -- tour 3, khởi hành 25/12/2026
SET @lich_b    = 12;   -- tour 4, khởi hành 25/12/2026 (lịch khác với lịch A)

USE TourBookingDB;

-- Kiểm tra hai lịch (chỉ hiển thị, không thay đổi dữ liệu).
SELECT d.id, d.tour_id, d.departure_date, DATEDIFF(d.departure_date, CURDATE()) AS con_ngay,
       d.min_participants, d.active + 0 AS dang_active, d.total_seats, d.available_seats
  FROM tour_departures d
 WHERE d.id IN (@lich_a, @lich_b);

-- Cảnh báo nếu lịch không còn đủ điều kiện (chỉ hiển thị, script vẫn chạy).
SELECT CONCAT('CANH BAO: lich ', d.id, ' khong con dat du dieu kien (can >= 12 ngay, khong co nguong gom)') AS thong_bao
  FROM tour_departures d
 WHERE d.id IN (@lich_a, @lich_b)
   AND (d.min_participants IS NOT NULL OR d.departure_date < CURDATE() + INTERVAL 12 DAY);

-- Bước 1: dọn đơn demo cũ (đúng thứ tự khoá ngoại).
DELETE FROM booking_passengers
 WHERE detail_id IN (SELECT bd.id FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
                     WHERE b.code LIKE 'TBDEMODP%');
DELETE FROM booking_details
 WHERE booking_id IN (SELECT id FROM bookings WHERE code LIKE 'TBDEMODP%');
DELETE FROM payments
 WHERE booking_id IN (SELECT id FROM bookings WHERE code LIKE 'TBDEMODP%');
DELETE FROM booking_status_history
 WHERE booking_id IN (SELECT id FROM bookings WHERE code LIKE 'TBDEMODP%');
DELETE FROM coupon_usages
 WHERE booking_id IN (SELECT id FROM bookings WHERE code LIKE 'TBDEMODP%');
DELETE FROM bookings WHERE code LIKE 'TBDEMODP%';

-- Bước 2: trả lại chỗ. Sổ chỗ = tổng khách của đơn CHƯA HUỶ (đơn demo cũ đã xoá ở trên nên không còn bị tính).
UPDATE tour_departures d
   SET d.available_seats = d.total_seats - COALESCE((
           SELECT SUM(bd.num_adults + bd.num_children)
             FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
            WHERE bd.departure_id = d.id AND b.status <> 'CANCELLED'), 0),
       d.updated_at = NOW()
 WHERE d.id IN (@lich_a, @lich_b);

-- Bước 3: đơn A TBDEMODP1 (An, 2 người lớn, CONFIRMED, đặt cọc 30%).
INSERT INTO bookings (code, user_id, booking_date, customer_name, customer_email, customer_phone,
                      customer_address, total_amount, promotion_id, discount_amount, status,
                      note, payment_method, deposit_percent, created_at, updated_at)
SELECT 'TBDEMODP1', u.id, NOW(), u.full_name, u.email, u.phone,
       u.address, 2 * d.price_adult, NULL, 0, 'CONFIRMED',
       NULL, 'BANK_TRANSFER', 30, NOW(), NOW()
  FROM users u JOIN tour_departures d ON d.id = @lich_a
 WHERE u.email = 'an.nguyen@gmail.com';

-- Bước 3b: đơn B TBDEMODP2 (Bình, 2 người lớn, CONFIRMED, đặt cọc 30%).
INSERT INTO bookings (code, user_id, booking_date, customer_name, customer_email, customer_phone,
                      customer_address, total_amount, promotion_id, discount_amount, status,
                      note, payment_method, deposit_percent, created_at, updated_at)
SELECT 'TBDEMODP2', u.id, NOW(), u.full_name, u.email, u.phone,
       u.address, 2 * d.price_adult, NULL, 0, 'CONFIRMED',
       NULL, 'BANK_TRANSFER', 30, NOW(), NOW()
  FROM users u JOIN tour_departures d ON d.id = @lich_b
 WHERE u.email = 'binh.tran@gmail.com';

-- Chi tiết đơn (giá lấy từ lịch của đơn).
INSERT INTO booking_details (booking_id, departure_id, tour_name_snapshot, num_adults, num_children,
                             unit_price_adult, unit_price_child, subtotal)
SELECT b.id, d.id, t.name, 2, 0, d.price_adult, d.price_child, 2 * d.price_adult
  FROM bookings b JOIN tour_departures d ON d.id = @lich_a JOIN tours t ON t.id = d.tour_id
 WHERE b.code = 'TBDEMODP1';
INSERT INTO booking_details (booking_id, departure_id, tour_name_snapshot, num_adults, num_children,
                             unit_price_adult, unit_price_child, subtotal)
SELECT b.id, d.id, t.name, 2, 0, d.price_adult, d.price_child, 2 * d.price_adult
  FROM bookings b JOIN tour_departures d ON d.id = @lich_b JOIN tours t ON t.id = d.tour_id
 WHERE b.code = 'TBDEMODP2';

-- Hành khách (có họ tên).
INSERT INTO booking_passengers (detail_id, full_name, passenger_type, gender, birth_date, id_number,
                                phone, single_room, note)
SELECT bd.id, v.ten, 'ADULT', v.gt, NULL, NULL, NULL, 0, NULL
  FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
  JOIN (SELECT 'Nguyễn Văn An' AS ten, 'MALE' AS gt
        UNION ALL SELECT 'Nguyễn Thị Mai', 'FEMALE') v
 WHERE b.code = 'TBDEMODP1';
INSERT INTO booking_passengers (detail_id, full_name, passenger_type, gender, birth_date, id_number,
                                phone, single_room, note)
SELECT bd.id, v.ten, 'ADULT', v.gt, NULL, NULL, NULL, 0, NULL
  FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
  JOIN (SELECT 'Trần Thị Bình' AS ten, 'FEMALE' AS gt
        UNION ALL SELECT 'Trần Văn Dũng', 'MALE') v
 WHERE b.code = 'TBDEMODP2';

-- Thanh toán: cọc 30% đã PAID (làm tròn tới 1.000đ), phần còn lại PENDING với hạn riêng của từng đơn.
INSERT INTO payments (booking_id, amount, method, status, kind, due_date, last_reminded_on, txn_ref,
                      paid_at, note, created_at, updated_at)
SELECT b.id, ROUND(b.total_amount * 0.30, -3), 'BANK_TRANSFER', 'PAID', 'DEPOSIT', NULL, NULL, NULL,
       NOW(), NULL, NOW(), NOW()
  FROM bookings b WHERE b.code IN ('TBDEMODP1', 'TBDEMODP2');
INSERT INTO payments (booking_id, amount, method, status, kind, due_date, last_reminded_on, txn_ref,
                      paid_at, note, created_at, updated_at)
SELECT b.id, b.total_amount - ROUND(b.total_amount * 0.30, -3), 'BANK_TRANSFER', 'PENDING', 'BALANCE',
       CURDATE() + INTERVAL 2 DAY, NULL, NULL, NULL, NULL, NOW(), NOW()
  FROM bookings b WHERE b.code = 'TBDEMODP1';
INSERT INTO payments (booking_id, amount, method, status, kind, due_date, last_reminded_on, txn_ref,
                      paid_at, note, created_at, updated_at)
SELECT b.id, b.total_amount - ROUND(b.total_amount * 0.30, -3), 'BANK_TRANSFER', 'PENDING', 'BALANCE',
       CURDATE() - INTERVAL 1 DAY, NULL, NULL, NULL, NULL, NOW(), NOW()
  FROM bookings b WHERE b.code = 'TBDEMODP2';

-- Lịch sử trạng thái ban đầu (NULL -> trạng thái hiện tại).
INSERT INTO booking_status_history (booking_id, from_status, to_status, changed_by_id, reason, changed_at)
SELECT b.id, NULL, b.status, NULL, 'Khách đặt tour có đặt cọc (demo)', b.booking_date
  FROM bookings b WHERE b.code IN ('TBDEMODP1', 'TBDEMODP2');

-- Bước 4: tính lại chỗ của hai lịch sau khi tạo đơn (idempotent: chạy lại không trừ dồn).
UPDATE tour_departures d
   SET d.available_seats = d.total_seats - COALESCE((
           SELECT SUM(bd.num_adults + bd.num_children)
             FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
            WHERE bd.departure_id = d.id AND b.status <> 'CANCELLED'), 0),
       d.updated_at = NOW()
 WHERE d.id IN (@lich_a, @lich_b);

-- Tóm tắt hai đơn.
SELECT b.code, b.status, b.total_amount AS tong_tien, b.deposit_percent AS phan_tram_coc,
       d.id AS lich_id, d.departure_date AS ngay_di
  FROM bookings b JOIN booking_details bd ON bd.booking_id = b.id JOIN tour_departures d ON d.id = bd.departure_id
 WHERE b.code IN ('TBDEMODP1', 'TBDEMODP2')
 ORDER BY b.code;

-- Tóm tắt các khoản thanh toán.
SELECT b.code, p.kind AS loai, p.amount AS so_tien, p.status AS trang_thai, p.due_date AS han_tra
  FROM payments p JOIN bookings b ON b.id = p.booking_id
 WHERE b.code IN ('TBDEMODP1', 'TBDEMODP2')
 ORDER BY b.code, p.kind;

-- Tóm tắt chỗ của hai lịch.
SELECT d.id AS lich_id, d.total_seats AS tong_cho, d.available_seats AS con_cho, d.min_participants AS nguong
  FROM tour_departures d
 WHERE d.id IN (@lich_a, @lich_b)
 ORDER BY d.id;
