-- Hai câu truy vấn minh hoạ kho vector nằm TRONG MariaDB (mở bằng HeidiSQL, chạy từng câu bằng cách bôi đen rồi F9).
-- Điều kiện: đã chạy 07_vector_store.sql và ứng dụng đã lập chỉ mục (bảng vector_store có dữ liệu - xem /admin/ai).
USE TourBookingDB;

-- (a) Xem vector "đọc được": mỗi tour = một dòng, embedding là mảng số thực; ở đây chỉ in 80 ký tự đầu của vector cho gọn.
--     tour_id và danh mục lấy từ cột metadata (văn bản JSON) bằng JSON_VALUE; content là đoạn mô tả đã được nhúng.
SELECT JSON_VALUE(metadata, '$.tourId')   AS tour_id,
       JSON_VALUE(metadata, '$.category') AS danh_muc,
       LEFT(content, 60)                  AS noi_dung,
       LEFT(VEC_ToText(embedding), 80)    AS vector_80_ky_tu_dau
FROM vector_store
ORDER BY CAST(JSON_VALUE(metadata, '$.tourId') AS UNSIGNED);

-- (b) Tìm 5 tour GIỐNG tour số 1 nhất hoàn toàn bằng SQL: không cần gọi API nhúng, chỉ so vector đã lưu.
--     VEC_DISTANCE_COSINE trả khoảng cách cosine (càng nhỏ càng giống); 1 - khoảng cách = độ giống (1 là giống hệt).
--     Bảng tours được nối qua tourId trong metadata để hiện tên tour thật; loại chính tour số 1 khỏi kết quả.
SELECT t.id,
       t.name AS ten_tour,
       ROUND(1 - VEC_DISTANCE_COSINE(v.embedding, goc.embedding), 3) AS do_giong
FROM vector_store AS v
JOIN vector_store AS goc ON CAST(JSON_VALUE(goc.metadata, '$.tourId') AS UNSIGNED) = 1
JOIN tours        AS t   ON t.id = CAST(JSON_VALUE(v.metadata, '$.tourId') AS UNSIGNED)
WHERE t.id <> 1
ORDER BY VEC_DISTANCE_COSINE(v.embedding, goc.embedding)
LIMIT 5;
