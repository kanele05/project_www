-- Dữ liệu demo cho buổi bảo vệ: "Tour chắc chắn khởi hành" (gom khách) và "Đặt cọc". Chạy bằng tourapp SAU 02_setup.sql.
-- Chạy lại NGAY trước buổi demo: ứng dụng khởi động khoảng 1 phút là bộ hẹn giờ đã xử lý (huỷ) các đơn demo quá hạn.
-- Chạy lại nhiều lần vẫn an toàn: mỗi phần tự xoá dữ liệu demo cũ của mình rồi tạo lại.
USE TourBookingDB;

-- ====================================================================================================
-- Phần 1. Tour chắc chắn khởi hành (gom khách)
-- ====================================================================================================
-- Dữ liệu demo "Tour chắc chắn khởi hành" (mục 16 SPEC_CHUNG.md).
-- Chạy lại nhiều lần vẫn đưa CSDL về đúng trạng thái demo: xoá đơn TBDEMOUF cũ rồi tạo lại.
-- Chạy NGAY trước buổi demo. Không dùng procedure/function/trigger/CHECK.
--
-- Lịch A (đủ ngưỡng trực tiếp): id 3 = Phú Quốc 3N2Đ, ngày đi 25/12/2026, còn đủ ngày (> 10).
-- Lịch B (bị huỷ do thiếu khách): id 6 = Nha Trang 4N3Đ, KHÁC tour với lịch A (tour 2 so với tour 1).
--   Lịch B được dời về CURDATE()+4 nên hạn chốt (ngày đi - 5) đã qua: bộ hẹn giờ sẽ tự đóng nó ở lần chạy đầu tiên.
-- Cả hai id đã kiểm: tồn tại, active = 1. Muốn đổi thì sửa hai biến dưới đây.
SET @lich_gom   = 3;   -- lịch A
SET @lich_thieu = 6;   -- lịch B


-- Kiểm tra hai lịch (chỉ hiển thị, không thay đổi dữ liệu).
SELECT d.id, d.tour_id, d.active + 0 AS dang_active, DATEDIFF(d.departure_date, CURDATE()) AS con_ngay
FROM tour_departures d
WHERE d.id IN (@lich_gom, @lich_thieu);

-- Bước 1: dọn đơn demo cũ (đúng thứ tự khoá ngoại).
DELETE FROM booking_passengers
 WHERE detail_id IN (SELECT bd.id FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
                     WHERE b.code LIKE 'TBDEMOUF%');
DELETE FROM booking_details
 WHERE booking_id IN (SELECT id FROM bookings WHERE code LIKE 'TBDEMOUF%');
DELETE FROM payments
 WHERE booking_id IN (SELECT id FROM bookings WHERE code LIKE 'TBDEMOUF%');
DELETE FROM booking_status_history
 WHERE booking_id IN (SELECT id FROM bookings WHERE code LIKE 'TBDEMOUF%');
DELETE FROM coupon_usages
 WHERE booking_id IN (SELECT id FROM bookings WHERE code LIKE 'TBDEMOUF%');
DELETE FROM bookings WHERE code LIKE 'TBDEMOUF%';

-- Bước 2: lịch B (demo huỷ do thiếu khách).
-- Giữ độ dài chuyến cũ: lấy số ngày trước khi đổi ngày đi.
SET @len_b = (SELECT DATEDIFF(return_date, departure_date) FROM tour_departures WHERE id = @lich_thieu);
UPDATE tour_departures
   SET departure_date   = CURDATE() + INTERVAL 4 DAY,
       return_date      = CURDATE() + INTERVAL (4 + @len_b) DAY,
       active           = 1,
       guarantee_status = 'GATHERING',
       updated_at       = NOW()
 WHERE id = @lich_thieu;

-- Đơn TBDEMOUF1: An, 2 người lớn, CONFIRMED, đã thanh toán đủ.
INSERT INTO bookings (code, user_id, booking_date, customer_name, customer_email, customer_phone,
                      customer_address, total_amount, promotion_id, discount_amount, status,
                      note, payment_method, created_at, updated_at)
SELECT 'TBDEMOUF1', u.id, NOW() - INTERVAL 2 HOUR, u.full_name, u.email, u.phone,
       u.address, 2 * d.price_adult, NULL, 0, 'CONFIRMED',
       NULL, 'BANK_TRANSFER', NOW(), NOW()
  FROM users u JOIN tour_departures d ON d.id = @lich_thieu
 WHERE u.email = 'khanglehoang2602@gmail.com';

-- Đơn TBDEMOUF2: Bình, 1 người lớn, PENDING, chờ thanh toán.
INSERT INTO bookings (code, user_id, booking_date, customer_name, customer_email, customer_phone,
                      customer_address, total_amount, promotion_id, discount_amount, status,
                      note, payment_method, created_at, updated_at)
SELECT 'TBDEMOUF2', u.id, NOW() - INTERVAL 2 HOUR, u.full_name, u.email, u.phone,
       u.address, 1 * d.price_adult, NULL, 0, 'PENDING',
       NULL, 'BANK_TRANSFER', NOW(), NOW()
  FROM users u JOIN tour_departures d ON d.id = @lich_thieu
 WHERE u.email = 'khanglehoang2602+binh@gmail.com';

-- Chi tiết đơn (giá lấy từ lịch B).
INSERT INTO booking_details (booking_id, departure_id, tour_name_snapshot, num_adults, num_children,
                             unit_price_adult, unit_price_child, subtotal)
SELECT b.id, d.id, t.name, 2, 0, d.price_adult, d.price_child, 2 * d.price_adult
  FROM bookings b JOIN tour_departures d ON d.id = @lich_thieu JOIN tours t ON t.id = d.tour_id
 WHERE b.code = 'TBDEMOUF1';
INSERT INTO booking_details (booking_id, departure_id, tour_name_snapshot, num_adults, num_children,
                             unit_price_adult, unit_price_child, subtotal)
SELECT b.id, d.id, t.name, 1, 0, d.price_adult, d.price_child, 1 * d.price_adult
  FROM bookings b JOIN tour_departures d ON d.id = @lich_thieu JOIN tours t ON t.id = d.tour_id
 WHERE b.code = 'TBDEMOUF2';

-- Hành khách (có họ tên).
INSERT INTO booking_passengers (detail_id, full_name, passenger_type, gender, birth_date, id_number,
                                phone, single_room, note)
SELECT bd.id, v.ten, 'ADULT', v.gt, NULL, NULL, NULL, 0, NULL
  FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
  JOIN (SELECT 'Nguyễn Văn An' AS ten, 'MALE' AS gt
        UNION ALL SELECT 'Nguyễn Thị Mai', 'FEMALE') v
 WHERE b.code = 'TBDEMOUF1';
INSERT INTO booking_passengers (detail_id, full_name, passenger_type, gender, birth_date, id_number,
                                phone, single_room, note)
SELECT bd.id, 'Trần Thị Bình', 'ADULT', 'FEMALE', NULL, NULL, NULL, 0, NULL
  FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
 WHERE b.code = 'TBDEMOUF2';

-- Thanh toán: UF1 đã thu đủ, UF2 chờ thu.
INSERT INTO payments (booking_id, amount, method, status, txn_ref, paid_at, note, created_at, updated_at)
SELECT b.id, b.total_amount, 'BANK_TRANSFER', 'PAID', NULL, NOW() - INTERVAL 1 HOUR,
       NULL, NOW(), NOW()
  FROM bookings b WHERE b.code = 'TBDEMOUF1';
INSERT INTO payments (booking_id, amount, method, status, txn_ref, paid_at, note, created_at, updated_at)
SELECT b.id, b.total_amount, 'BANK_TRANSFER', 'PENDING', NULL, NULL,
       NULL, NOW(), NOW()
  FROM bookings b WHERE b.code = 'TBDEMOUF2';

-- Lịch sử trạng thái ban đầu (NULL -> trạng thái hiện tại).
INSERT INTO booking_status_history (booking_id, from_status, to_status, changed_by_id, reason, changed_at)
SELECT b.id, NULL, b.status, NULL, 'Khách đặt tour trên website', b.booking_date
  FROM bookings b WHERE b.code IN ('TBDEMOUF1', 'TBDEMOUF2');

-- Tính lại chỗ và ngưỡng lịch B: sổ chỗ = tổng khách của đơn CHƯA HUỶ; ngưỡng = đã đặt + 5.
SET @sold_b = (SELECT COALESCE(SUM(bd.num_adults + bd.num_children), 0)
                 FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
                WHERE bd.departure_id = @lich_thieu AND b.status <> 'CANCELLED');
UPDATE tour_departures
   SET available_seats  = total_seats - @sold_b,
       min_participants = @sold_b + 5,
       guarantee_status = 'GATHERING',
       active           = 1,
       updated_at       = NOW()
 WHERE id = @lich_thieu;

-- Bước 3: lịch A (demo đủ ngưỡng trực tiếp), ngưỡng = đã đặt + 3.
SET @sold_a = (SELECT COALESCE(SUM(bd.num_adults + bd.num_children), 0)
                 FROM booking_details bd JOIN bookings b ON b.id = bd.booking_id
                WHERE bd.departure_id = @lich_gom AND b.status <> 'CANCELLED');
UPDATE tour_departures
   SET available_seats = total_seats - @sold_a,
       active          = 1,
       updated_at      = NOW()
 WHERE id = @lich_gom;
-- Nếu đã đặt + 3 vượt tổng số chỗ thì báo lỗi và KHÔNG đặt ngưỡng.
SELECT CONCAT('LOI: lich ', @lich_gom, ' da dat ', @sold_a, ' khach, + 3 vuot tong so cho. Khong dat nguong.') AS thong_bao
  FROM DUAL
 WHERE @sold_a + 3 > (SELECT total_seats FROM tour_departures WHERE id = @lich_gom);
UPDATE tour_departures
   SET min_participants = @sold_a + 3,
       guarantee_status = 'GATHERING',
       updated_at       = NOW()
 WHERE id = @lich_gom
   AND @sold_a + 3 <= total_seats;

-- Tóm tắt hai lịch.
SELECT d.id AS lich_id,
       t.name AS tour,
       d.departure_date AS ngay_di,
       DATE_SUB(d.departure_date, INTERVAL 5 DAY) AS han_chot,
       (d.total_seats - d.available_seats) AS da_dat,
       d.min_participants AS toi_thieu,
       d.guarantee_status AS trang_thai,
       d.active + 0 AS active
  FROM tour_departures d JOIN tours t ON t.id = d.tour_id
 WHERE d.id IN (@lich_gom, @lich_thieu)
 ORDER BY d.id;

-- ====================================================================================================
-- Phần 2. Đặt cọc (chạy sau phần 1)
-- ====================================================================================================
-- Dữ liệu demo "Đặt cọc" (SPEC_CHUNG mục 17). Chạy lại nhiều lần vẫn đưa CSDL về đúng trạng thái demo:
-- xoá đơn TBDEMODP cũ (kèm khoản thanh toán, khách, chi tiết, lịch sử) rồi tạo lại và trả lại chỗ.
-- Không dùng CHECK/procedure/function/trigger.
--
-- Đơn A TBDEMODP1 (An): lịch A không có ngưỡng gom, còn đủ ngày (>= 12). Đã cọc 30%, phần còn lại hạn = CURDATE()+2
--   -> bộ hẹn giờ gửi thư nhắc ngay khi chạy.
-- Đơn B TBDEMODP2 (Bình): lịch B khác lịch A. Đã cọc 30%, phần còn lại hạn = CURDATE()-1 (đã quá hạn)
--   -> bấm "Chạy kiểm tra hạn thanh toán ngay" sẽ huỷ đơn này và giữ cọc.
-- Cả hai lịch đã kiểm: tồn tại, active = 1, min_participants IS NULL. Muốn đổi thì sửa hai biến dưới đây.
SET @lich_a    = 9;    -- tour 3, khởi hành 25/12/2026
SET @lich_b    = 12;   -- tour 4, khởi hành 25/12/2026 (lịch khác với lịch A)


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
 WHERE u.email = 'khanglehoang2602@gmail.com';

-- Bước 3b: đơn B TBDEMODP2 (Bình, 2 người lớn, CONFIRMED, đặt cọc 30%).
INSERT INTO bookings (code, user_id, booking_date, customer_name, customer_email, customer_phone,
                      customer_address, total_amount, promotion_id, discount_amount, status,
                      note, payment_method, deposit_percent, created_at, updated_at)
SELECT 'TBDEMODP2', u.id, NOW(), u.full_name, u.email, u.phone,
       u.address, 2 * d.price_adult, NULL, 0, 'CONFIRMED',
       NULL, 'BANK_TRANSFER', 30, NOW(), NOW()
  FROM users u JOIN tour_departures d ON d.id = @lich_b
 WHERE u.email = 'khanglehoang2602+binh@gmail.com';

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
