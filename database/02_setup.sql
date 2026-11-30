-- Dựng CSDL TourBookingDB từ đầu: XOÁ mọi bảng cũ, tạo 18 bảng (MariaDB), rồi đổ dữ liệu mẫu (ngày tháng tính theo NOW()).
-- Chạy bằng tài khoản tourapp SAU 01_create_database.sql. Chạy lại bao nhiêu lần cũng được, nhưng mất hết dữ liệu đang có.
-- Không dùng CHECK / Function / Stored Procedure / Trigger: mọi ràng buộc nghiệp vụ nằm ở tầng Java.
USE TourBookingDB;

-- ====================================================================================================
-- Phần 1. Xoá bảng cũ (đúng thứ tự khoá ngoại)
-- ====================================================================================================
DROP TABLE IF EXISTS vector_store;
DROP TABLE IF EXISTS user_events;
DROP TABLE IF EXISTS booking_passengers;
DROP TABLE IF EXISTS coupon_usages;
DROP TABLE IF EXISTS payments;
DROP TABLE IF EXISTS booking_status_history;
DROP TABLE IF EXISTS reviews;
DROP TABLE IF EXISTS contact_messages;
DROP TABLE IF EXISTS password_reset_tokens;
DROP TABLE IF EXISTS tour_itineraries;

DROP TABLE IF EXISTS booking_details;
DROP TABLE IF EXISTS bookings;
DROP TABLE IF EXISTS promotions;
DROP TABLE IF EXISTS tour_departures;
DROP TABLE IF EXISTS tour_images;
DROP TABLE IF EXISTS tours;
DROP TABLE IF EXISTS tour_categories;
DROP TABLE IF EXISTS users;

-- ====================================================================================================
-- Phần 2. Cấu trúc 18 bảng
-- ====================================================================================================
CREATE TABLE users (
    id          BIGINT AUTO_INCREMENT NOT NULL,
    full_name   VARCHAR(100)   NOT NULL,
    email       VARCHAR(150)   NOT NULL,
    password    VARCHAR(100)   NOT NULL,
    phone       VARCHAR(20)        NULL,
    address     VARCHAR(255)       NULL,
    role        VARCHAR(20)    NOT NULL,
    enabled     BIT(1)            NOT NULL,
    created_at  DATETIME(6)        NULL,
    updated_at  DATETIME(6)        NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email)
) ENGINE=InnoDB;
CREATE INDEX idx_users_role ON users (role);

CREATE TABLE tour_categories (
    id          BIGINT AUTO_INCREMENT NOT NULL,
    name        VARCHAR(100)   NOT NULL,
    slug        VARCHAR(120)   NOT NULL,
    description VARCHAR(500)       NULL,
    image_url   VARCHAR(255)       NULL,
    active      BIT(1)            NOT NULL,
    created_at  DATETIME(6)        NULL,
    updated_at  DATETIME(6)        NULL,
    CONSTRAINT pk_tour_categories PRIMARY KEY (id),
    CONSTRAINT uk_tour_categories_name UNIQUE (name),
    CONSTRAINT uk_tour_categories_slug UNIQUE (slug)
) ENGINE=InnoDB;

CREATE TABLE tours (
    id                 BIGINT AUTO_INCREMENT NOT NULL,
    code               VARCHAR(30)    NOT NULL,
    name               VARCHAR(200)   NOT NULL,
    slug               VARCHAR(250)   NOT NULL,
    short_description  VARCHAR(500)       NULL,
    description        LONGTEXT          NULL,
    itinerary          LONGTEXT          NULL,
    departure_location VARCHAR(100)   NOT NULL,
    destination        VARCHAR(100)   NOT NULL,
    duration_days      INT            NOT NULL,
    duration_nights    INT            NOT NULL,
    base_price         DECIMAL(15,2)  NOT NULL,
    thumbnail          VARCHAR(255)       NULL,
    transportation     VARCHAR(100)       NULL,
    featured           BIT(1)            NOT NULL,
    active             BIT(1)            NOT NULL,
    view_count         BIGINT         NOT NULL,

    search_text        VARCHAR(500)       NULL,
    category_id        BIGINT         NOT NULL,
    created_at         DATETIME(6)        NULL,
    updated_at         DATETIME(6)        NULL,
    CONSTRAINT pk_tours PRIMARY KEY (id),
    CONSTRAINT uk_tours_code UNIQUE (code),
    CONSTRAINT uk_tours_slug UNIQUE (slug),
    CONSTRAINT fk_tours_category FOREIGN KEY (category_id)
        REFERENCES tour_categories (id)
) ENGINE=InnoDB;
CREATE INDEX idx_tours_category    ON tours (category_id);
CREATE INDEX idx_tours_featured    ON tours (featured);
CREATE INDEX idx_tours_destination ON tours (destination);

CREATE TABLE tour_images (
    id         BIGINT AUTO_INCREMENT NOT NULL,
    tour_id    BIGINT        NOT NULL,
    image_path VARCHAR(255)  NOT NULL,
    caption    VARCHAR(255)      NULL,
    sort_order INT           NOT NULL,
    CONSTRAINT pk_tour_images PRIMARY KEY (id),
    CONSTRAINT fk_tour_images_tour FOREIGN KEY (tour_id)
        REFERENCES tours (id)
) ENGINE=InnoDB;
CREATE INDEX idx_tour_images_tour ON tour_images (tour_id);

CREATE TABLE tour_departures (
    id              BIGINT AUTO_INCREMENT NOT NULL,
    tour_id         BIGINT        NOT NULL,
    departure_date  DATE          NOT NULL,
    return_date     DATE          NOT NULL,
    total_seats     INT           NOT NULL,
    available_seats INT           NOT NULL,
    price_adult     DECIMAL(15,2) NOT NULL,
    price_child     DECIMAL(15,2) NOT NULL,
    active          BIT(1)           NOT NULL,
    min_participants INT              NULL,
    guarantee_status VARCHAR(20)      NULL,

    version         BIGINT        NOT NULL,
    created_at      DATETIME(6)       NULL,
    updated_at      DATETIME(6)       NULL,
    CONSTRAINT pk_tour_departures PRIMARY KEY (id),

    CONSTRAINT uk_tour_departures_tour_date UNIQUE (tour_id, departure_date),
    CONSTRAINT fk_tour_departures_tour FOREIGN KEY (tour_id)
        REFERENCES tours (id)
) ENGINE=InnoDB;
CREATE INDEX idx_tour_departures_date ON tour_departures (departure_date);

CREATE TABLE bookings (
    id               BIGINT AUTO_INCREMENT NOT NULL,
    code             VARCHAR(20)    NOT NULL,
    user_id          BIGINT         NOT NULL,
    booking_date     DATETIME(6)    NOT NULL,
    customer_name    VARCHAR(100)   NOT NULL,
    customer_email   VARCHAR(150)   NOT NULL,
    customer_phone   VARCHAR(20)    NOT NULL,
    customer_address VARCHAR(255)       NULL,

    total_amount     DECIMAL(15,2)  NOT NULL,

    promotion_id     BIGINT             NULL,
    discount_amount  DECIMAL(15,2)  NOT NULL,
    status           VARCHAR(20)    NOT NULL,
    note             VARCHAR(500)       NULL,
    payment_method   VARCHAR(30)        NULL,
    deposit_percent  INT                NULL,
    created_at       DATETIME(6)        NULL,
    updated_at       DATETIME(6)        NULL,
    CONSTRAINT pk_bookings PRIMARY KEY (id),
    CONSTRAINT uk_bookings_code UNIQUE (code),
    CONSTRAINT fk_bookings_user FOREIGN KEY (user_id)
        REFERENCES users (id)
) ENGINE=InnoDB;
CREATE INDEX idx_bookings_user   ON bookings (user_id);
CREATE INDEX idx_bookings_status ON bookings (status);
CREATE INDEX idx_bookings_date   ON bookings (booking_date);

CREATE TABLE booking_details (
    id                 BIGINT AUTO_INCREMENT NOT NULL,
    booking_id         BIGINT        NOT NULL,
    departure_id       BIGINT        NOT NULL,
    tour_name_snapshot VARCHAR(200)  NOT NULL,
    num_adults         INT           NOT NULL,
    num_children       INT           NOT NULL,
    unit_price_adult   DECIMAL(15,2) NOT NULL,
    unit_price_child   DECIMAL(15,2) NOT NULL,
    subtotal           DECIMAL(15,2) NOT NULL,
    CONSTRAINT pk_booking_details PRIMARY KEY (id),
    CONSTRAINT fk_booking_details_booking FOREIGN KEY (booking_id)
        REFERENCES bookings (id),
    CONSTRAINT fk_booking_details_departure FOREIGN KEY (departure_id)
        REFERENCES tour_departures (id)
) ENGINE=InnoDB;
CREATE INDEX idx_booking_details_booking   ON booking_details (booking_id);
CREATE INDEX idx_booking_details_departure ON booking_details (departure_id);

CREATE TABLE tour_itineraries (
    id            BIGINT AUTO_INCREMENT NOT NULL,
    tour_id       BIGINT         NOT NULL,
    day_no        INT            NOT NULL,
    title         VARCHAR(200)   NOT NULL,
    description   VARCHAR(2000)      NULL,
    meals         VARCHAR(100)       NULL,
    accommodation VARCHAR(150)       NULL,
    CONSTRAINT pk_tour_itineraries PRIMARY KEY (id),

    CONSTRAINT uk_tour_itineraries_tour_day UNIQUE (tour_id, day_no),
    CONSTRAINT fk_tour_itineraries_tour FOREIGN KEY (tour_id)
        REFERENCES tours (id)
) ENGINE=InnoDB;
CREATE INDEX idx_tour_itineraries_tour ON tour_itineraries (tour_id);

CREATE TABLE booking_passengers (
    id             BIGINT AUTO_INCREMENT NOT NULL,
    detail_id      BIGINT         NOT NULL,
    full_name      VARCHAR(100)   NOT NULL,
    passenger_type VARCHAR(10)    NOT NULL,
    gender         VARCHAR(10)        NULL,
    birth_date     DATE               NULL,
    id_number      VARCHAR(30)        NULL,
    phone          VARCHAR(20)        NULL,
    single_room    BIT(1)            NOT NULL,
    note           VARCHAR(255)       NULL,
    CONSTRAINT pk_booking_passengers PRIMARY KEY (id),
    CONSTRAINT fk_booking_passengers_detail FOREIGN KEY (detail_id)
        REFERENCES booking_details (id)
) ENGINE=InnoDB;
CREATE INDEX idx_booking_passengers_detail ON booking_passengers (detail_id);

CREATE TABLE payments (
    id         BIGINT AUTO_INCREMENT NOT NULL,
    booking_id BIGINT         NOT NULL,
    amount     DECIMAL(15,2)  NOT NULL,
    method     VARCHAR(30)    NOT NULL,
    status     VARCHAR(20)    NOT NULL,
    kind       VARCHAR(20)    NOT NULL DEFAULT 'FULL',
    due_date   DATE               NULL,
    last_reminded_on DATE         NULL,
    txn_ref    VARCHAR(50)        NULL,
    paid_at    DATETIME(6)        NULL,
    note       VARCHAR(255)       NULL,
    created_at DATETIME(6)        NULL,
    updated_at DATETIME(6)        NULL,
    CONSTRAINT pk_payments PRIMARY KEY (id),
    CONSTRAINT fk_payments_booking FOREIGN KEY (booking_id)
        REFERENCES bookings (id)
) ENGINE=InnoDB;
CREATE INDEX idx_payments_booking ON payments (booking_id);
CREATE INDEX idx_payments_status  ON payments (status);
CREATE INDEX idx_payments_kind_due ON payments (kind, status, due_date);

CREATE INDEX idx_payments_txn_ref ON payments (txn_ref);

CREATE TABLE booking_status_history (
    id            BIGINT AUTO_INCREMENT NOT NULL,
    booking_id    BIGINT        NOT NULL,
    from_status   VARCHAR(20)       NULL,
    to_status     VARCHAR(20)   NOT NULL,
    changed_by_id BIGINT            NULL,
    reason        VARCHAR(255)      NULL,
    changed_at    DATETIME(6)   NOT NULL,
    CONSTRAINT pk_booking_status_history PRIMARY KEY (id),
    CONSTRAINT fk_booking_status_history_booking FOREIGN KEY (booking_id)
        REFERENCES bookings (id),
    CONSTRAINT fk_booking_status_history_user FOREIGN KEY (changed_by_id)
        REFERENCES users (id)
) ENGINE=InnoDB;
CREATE INDEX idx_booking_status_history_booking ON booking_status_history (booking_id);
CREATE INDEX idx_booking_status_history_time    ON booking_status_history (changed_at);

CREATE TABLE promotions (
    id                   BIGINT AUTO_INCREMENT NOT NULL,
    code                 VARCHAR(30)    NOT NULL,
    name                 VARCHAR(150)   NOT NULL,
    description          VARCHAR(500)       NULL,
    discount_type        VARCHAR(20)    NOT NULL,
    discount_value       DECIMAL(15,2)  NOT NULL,
    max_discount         DECIMAL(15,2)      NULL,
    min_order_amount     DECIMAL(15,2)  NOT NULL,
    usage_limit          INT                NULL,
    usage_limit_per_user INT                NULL,
    used_count           INT            NOT NULL,
    start_at             DATETIME(6)    NOT NULL,
    end_at               DATETIME(6)    NOT NULL,
    active               BIT(1)            NOT NULL,
    created_at           DATETIME(6)        NULL,
    updated_at           DATETIME(6)        NULL,
    CONSTRAINT pk_promotions PRIMARY KEY (id),
    CONSTRAINT uk_promotions_code UNIQUE (code)
) ENGINE=InnoDB;
CREATE INDEX idx_promotions_active ON promotions (active);
CREATE INDEX idx_promotions_period ON promotions (start_at, end_at);

ALTER TABLE bookings
    ADD CONSTRAINT fk_bookings_promotion FOREIGN KEY (promotion_id)
        REFERENCES promotions (id);
CREATE INDEX idx_bookings_promotion ON bookings (promotion_id);

CREATE TABLE coupon_usages (
    id              BIGINT AUTO_INCREMENT NOT NULL,
    promotion_id    BIGINT        NOT NULL,
    user_id         BIGINT        NOT NULL,
    booking_id      BIGINT        NOT NULL,
    discount_amount DECIMAL(15,2) NOT NULL,
    used_at         DATETIME(6)   NOT NULL,
    CONSTRAINT pk_coupon_usages PRIMARY KEY (id),

    CONSTRAINT uk_coupon_usages_booking UNIQUE (booking_id),
    CONSTRAINT fk_coupon_usages_promotion FOREIGN KEY (promotion_id)
        REFERENCES promotions (id),
    CONSTRAINT fk_coupon_usages_user FOREIGN KEY (user_id)
        REFERENCES users (id),
    CONSTRAINT fk_coupon_usages_booking FOREIGN KEY (booking_id)
        REFERENCES bookings (id)
) ENGINE=InnoDB;
CREATE INDEX idx_coupon_usages_promotion ON coupon_usages (promotion_id);
CREATE INDEX idx_coupon_usages_user      ON coupon_usages (user_id);

CREATE TABLE reviews (
    id          BIGINT AUTO_INCREMENT NOT NULL,
    tour_id     BIGINT          NOT NULL,
    user_id     BIGINT          NOT NULL,
    booking_id  BIGINT              NULL,
    rating      INT             NOT NULL,
    title       VARCHAR(200)        NULL,
    content     VARCHAR(1000)   NOT NULL,
    approved    BIT(1)             NOT NULL,
    admin_reply VARCHAR(1000)       NULL,
    replied_at  DATETIME(6)         NULL,
    created_at  DATETIME(6)         NULL,
    updated_at  DATETIME(6)         NULL,
    CONSTRAINT pk_reviews PRIMARY KEY (id),
    CONSTRAINT uk_reviews_user_tour UNIQUE (user_id, tour_id),
    CONSTRAINT fk_reviews_tour FOREIGN KEY (tour_id)
        REFERENCES tours (id),
    CONSTRAINT fk_reviews_user FOREIGN KEY (user_id)
        REFERENCES users (id),
    CONSTRAINT fk_reviews_booking FOREIGN KEY (booking_id)
        REFERENCES bookings (id)
) ENGINE=InnoDB;
CREATE INDEX idx_reviews_tour     ON reviews (tour_id);
CREATE INDEX idx_reviews_approved ON reviews (approved);

CREATE TABLE contact_messages (
    id            BIGINT AUTO_INCREMENT NOT NULL,
    full_name     VARCHAR(100)   NOT NULL,
    email         VARCHAR(150)   NOT NULL,
    phone         VARCHAR(20)        NULL,
    subject       VARCHAR(200)   NOT NULL,
    content       VARCHAR(2000)  NOT NULL,
    status        VARCHAR(20)    NOT NULL,
    tour_id       BIGINT             NULL,
    handled_by_id BIGINT             NULL,
    reply_note    VARCHAR(1000)      NULL,
    handled_at    DATETIME(6)        NULL,
    created_at    DATETIME(6)        NULL,
    updated_at    DATETIME(6)        NULL,
    CONSTRAINT pk_contact_messages PRIMARY KEY (id),
    CONSTRAINT fk_contact_messages_tour FOREIGN KEY (tour_id)
        REFERENCES tours (id),
    CONSTRAINT fk_contact_messages_user FOREIGN KEY (handled_by_id)
        REFERENCES users (id)
) ENGINE=InnoDB;
CREATE INDEX idx_contact_messages_status  ON contact_messages (status);
CREATE INDEX idx_contact_messages_created ON contact_messages (created_at);

CREATE TABLE password_reset_tokens (
    id         BIGINT AUTO_INCREMENT NOT NULL,
    user_id    BIGINT        NOT NULL,
    token      VARCHAR(100)  NOT NULL,
    expires_at DATETIME(6)   NOT NULL,
    used_at    DATETIME(6)       NULL,
    created_at DATETIME(6)       NULL,
    updated_at DATETIME(6)       NULL,
    CONSTRAINT pk_password_reset_tokens PRIMARY KEY (id),
    CONSTRAINT uk_password_reset_tokens_token UNIQUE (token),
    CONSTRAINT fk_password_reset_tokens_user FOREIGN KEY (user_id)
        REFERENCES users (id)
) ENGINE=InnoDB;
CREATE INDEX idx_password_reset_tokens_user ON password_reset_tokens (user_id);

CREATE TABLE user_events (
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
CREATE INDEX idx_user_events_tour    ON user_events (tour_id, event_type);
CREATE INDEX idx_user_events_time    ON user_events (occurred_at);
CREATE INDEX idx_user_events_session ON user_events (session_id);
CREATE INDEX idx_user_events_user    ON user_events (user_id);

-- Kho vector của phần AI (Spring AI MariaDB Vector Store). metadata là LONGTEXT chứ KHÔNG phải JSON vì kiểu JSON của MariaDB
-- tự sinh ràng buộc CHECK (json_valid) mà đề bài cấm; JSON_VALUE/JSON_EXTRACT vẫn chạy được trên văn bản.
-- VECTOR(3072) = số chiều của gemini-embedding-001; đổi mô hình/số chiều thì sửa số này (và app.ai.embedding-dimensions) rồi chạy lại phần vector_store trong 05_upgrade_existing_db.sql.
CREATE TABLE vector_store (
    id        UUID         NOT NULL DEFAULT uuid(),
    content   TEXT             NULL,
    metadata  LONGTEXT         NULL,
    embedding VECTOR(3072) NOT NULL,
    CONSTRAINT pk_vector_store PRIMARY KEY (id),
    VECTOR INDEX idx_vector_store_embedding (embedding) DISTANCE=cosine
) ENGINE=InnoDB;

SELECT COUNT(*) AS so_check_constraint FROM information_schema.CHECK_CONSTRAINTS WHERE CONSTRAINT_SCHEMA = DATABASE();
SELECT COUNT(*) AS so_function         FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = DATABASE() AND ROUTINE_TYPE = 'FUNCTION';
SELECT COUNT(*) AS so_stored_procedure FROM information_schema.ROUTINES WHERE ROUTINE_SCHEMA = DATABASE() AND ROUTINE_TYPE = 'PROCEDURE';
SELECT COUNT(*) AS so_trigger          FROM information_schema.TRIGGERS WHERE TRIGGER_SCHEMA = DATABASE();
SELECT COUNT(*) AS so_bang             FROM information_schema.TABLES WHERE TABLE_SCHEMA = DATABASE() AND TABLE_TYPE = 'BASE TABLE';

-- ====================================================================================================
-- Phần 3. Dữ liệu mẫu: 4 tài khoản (mật khẩu 123456), 6 danh mục, 20 tour, lịch khởi hành, đơn hàng mẫu
-- ====================================================================================================
INSERT INTO users (id, full_name, email, password, phone, address, role, enabled, created_at, updated_at)
VALUES
 (1, 'Quản trị hệ thống', 'admin@tourbooking.vn',
     '$2a$10$XuHU4Pp6gFEL9A4GqPa2MO2pZwy9lxeFZYmmocoamnVUIayjOf0cG',
     '0909000001', '12 Nguyễn Văn Bảo, Gò Vấp, TP. Hồ Chí Minh', 'ADMIN',    1, NOW(6), NOW(6)),
 (2, 'Nguyễn Văn An',     'khanglehoang2602@gmail.com',
     '$2a$10$XuHU4Pp6gFEL9A4GqPa2MO2pZwy9lxeFZYmmocoamnVUIayjOf0cG',
     '0912345678', '25 Lê Lợi, Quận 1, TP. Hồ Chí Minh',         'CUSTOMER', 1, NOW(6), NOW(6)),
 (3, 'Trần Thị Bình',     'khanglehoang2602+binh@gmail.com',
     '$2a$10$XuHU4Pp6gFEL9A4GqPa2MO2pZwy9lxeFZYmmocoamnVUIayjOf0cG',
     '0987654321', '48 Trần Hưng Đạo, Hải Châu, Đà Nẵng',        'CUSTOMER', 1, NOW(6), NOW(6)),
 (4, 'Lê Quốc Cường',     'cuong.le@gmail.com',
     '$2a$10$XuHU4Pp6gFEL9A4GqPa2MO2pZwy9lxeFZYmmocoamnVUIayjOf0cG',
     '0938111222', '77 Kim Mã, Ba Đình, Hà Nội',                 'CUSTOMER', 1, NOW(6), NOW(6));

INSERT INTO tour_categories (id, name, slug, description, image_url, active, created_at, updated_at)
VALUES
 (1, 'Du lịch biển đảo',           'du-lich-bien-dao',
     'Nghỉ dưỡng ven biển, lặn ngắm san hô và khám phá các hòn đảo.',
     '/images/categories/du-lich-bien-dao.svg',      1, NOW(6), NOW(6)),
 (2, 'Du lịch núi rừng',           'du-lich-nui-rung',
     'Chinh phục đỉnh cao, săn mây và trải nghiệm khí hậu vùng cao.',
     '/images/categories/du-lich-nui-rung.svg',      1, NOW(6), NOW(6)),
 (3, 'Du lịch văn hoá - tâm linh', 'du-lich-van-hoa-tam-linh',
     'Hành hương, thăm di tích lịch sử và các công trình kiến trúc cổ.',
     '/images/categories/du-lich-van-hoa-tam-linh.svg', 1, NOW(6), NOW(6)),
 (4, 'Du lịch nước ngoài',         'du-lich-nuoc-ngoai',
     'Các hành trình khám phá châu Á và châu Âu.',
     '/images/categories/du-lich-nuoc-ngoai.svg',    1, NOW(6), NOW(6)),
 (5, 'Du lịch sinh thái',          'du-lich-sinh-thai',
     'Miệt vườn, rừng ngập mặn và các khu bảo tồn thiên nhiên.',
     '/images/categories/du-lich-sinh-thai.svg',     1, NOW(6), NOW(6)),
 (6, 'Du lịch nghỉ dưỡng cao cấp', 'du-lich-nghi-duong-cao-cap',
     'Resort 4-5 sao, suối khoáng nóng và dịch vụ chăm sóc sức khoẻ.',
     '/images/categories/du-lich-nghi-duong-cao-cap.svg', 1, NOW(6), NOW(6));

INSERT INTO tours (id, code, name, slug, short_description, departure_location, destination,
                   duration_days, duration_nights, base_price, transportation,
                   featured, active, view_count, search_text, category_id, created_at, updated_at)
VALUES
 (1, 'PQ-3N2D', 'Phú Quốc - Đảo Ngọc 3N2Đ', 'phu-quoc-dao-ngoc-3n2d',
     'Câu cá, lặn ngắm san hô ở Hòn Thơm và ngắm hoàng hôn tại Sunset Sanato.',
     'TP. Hồ Chí Minh', 'Phú Quốc', 3, 2, 5990000, 'Máy bay', 1, 1, 0,
     'phu quoc - dao ngoc 3n2d phu quoc tp. ho chi minh pq-3n2d', 1, NOW(6), NOW(6)),

 (2, 'NT-4N3D', 'Nha Trang - Vịnh Ngọc 4N3Đ', 'nha-trang-vinh-ngoc-4n3d',
     'Tắm bùn khoáng, tham quan VinWonders và bốn đảo nổi tiếng của vịnh Nha Trang.',
     'TP. Hồ Chí Minh', 'Nha Trang', 4, 3, 4590000, 'Máy bay', 1, 1, 0,
     'nha trang - vinh ngoc 4n3d nha trang tp. ho chi minh nt-4n3d', 1, NOW(6), NOW(6)),

 (3, 'CD-3N2D', 'Côn Đảo - Tâm Linh & Biển Xanh 3N2Đ', 'con-dao-tam-linh-bien-xanh-3n2d',
     'Viếng nghĩa trang Hàng Dương, thăm nhà tù Côn Đảo và tắm biển Đầm Trầu.',
     'TP. Hồ Chí Minh', 'Côn Đảo', 3, 2, 6490000, 'Máy bay', 0, 1, 0,
     'con dao - tam linh & bien xanh 3n2d con dao tp. ho chi minh cd-3n2d', 1, NOW(6), NOW(6)),

 (4, 'HL-3N2D', 'Hạ Long - Kỳ Quan Vịnh Biển 3N2Đ', 'ha-long-ky-quan-vinh-bien-3n2d',
     'Du thuyền ngủ đêm trên vịnh, chèo kayak và khám phá hang Sửng Sốt.',
     'Hà Nội', 'Hạ Long', 3, 2, 3890000, 'Xe du lịch', 1, 1, 0,
     'ha long - ky quan vinh bien 3n2d ha long ha noi hl-3n2d', 1, NOW(6), NOW(6)),

 (5, 'QN-4N3D', 'Quy Nhơn - Phú Yên 4N3Đ', 'quy-nhon-phu-yen-4n3d',
     'Kỳ Co - Eo Gió, Gành Đá Đĩa và ghềnh Đá Dĩa Phú Yên.',
     'TP. Hồ Chí Minh', 'Quy Nhơn', 4, 3, 5190000, 'Máy bay', 0, 1, 0,
     'quy nhon - phu yen 4n3d quy nhon tp. ho chi minh qn-4n3d', 1, NOW(6), NOW(6)),

 (6, 'SP-3N2D', 'Sa Pa - Săn Mây Fansipan 3N2Đ', 'sa-pa-san-may-fansipan-3n2d',
     'Cáp treo lên đỉnh Fansipan, bản Cát Cát và chợ phiên vùng cao.',
     'Hà Nội', 'Sa Pa', 3, 2, 3290000, 'Xe giường nằm', 1, 1, 0,
     'sa pa - san may fansipan 3n2d sa pa ha noi sp-3n2d', 2, NOW(6), NOW(6)),

 (7, 'HG-4N3D', 'Hà Giang - Cao Nguyên Đá 4N3Đ', 'ha-giang-cao-nguyen-da-4n3d',
     'Đèo Mã Pí Lèng, sông Nho Quế và cột cờ Lũng Cú.',
     'Hà Nội', 'Hà Giang', 4, 3, 4190000, 'Xe du lịch', 0, 1, 0,
     'ha giang - cao nguyen da 4n3d ha giang ha noi hg-4n3d', 2, NOW(6), NOW(6)),

 (8, 'DL-3N2D', 'Đà Lạt - Thành Phố Ngàn Hoa 3N2Đ', 'da-lat-thanh-pho-ngan-hoa-3n2d',
     'Đồi chè Cầu Đất, thác Datanla và chợ đêm Đà Lạt.',
     'TP. Hồ Chí Minh', 'Đà Lạt', 3, 2, 2890000, 'Xe du lịch', 1, 1, 0,
     'da lat - thanh pho ngan hoa 3n2d da lat tp. ho chi minh dl-3n2d', 2, NOW(6), NOW(6)),

 (9, 'MC-3N2D', 'Mộc Châu - Mùa Hoa 3N2Đ', 'moc-chau-mua-hoa-3n2d',
     'Đồi chè trái tim, thác Dải Yếm và rừng thông bản Áng.',
     'Hà Nội', 'Mộc Châu', 3, 2, 2690000, 'Xe du lịch', 0, 1, 0,
     'moc chau - mua hoa 3n2d moc chau ha noi mc-3n2d', 2, NOW(6), NOW(6)),

 (10, 'HUE-4N3D', 'Huế - Đà Nẵng - Hội An 4N3Đ', 'hue-da-nang-hoi-an-4n3d',
     'Đại Nội, chùa Thiên Mụ, Bà Nà Hills và phố cổ Hội An về đêm.',
     'TP. Hồ Chí Minh', 'Huế', 4, 3, 5490000, 'Máy bay', 1, 1, 0,
     'hue - da nang - hoi an 4n3d hue tp. ho chi minh hue-4n3d', 3, NOW(6), NOW(6)),

 (11, 'NB-2N1D', 'Ninh Bình - Tràng An - Bái Đính 2N1Đ', 'ninh-binh-trang-an-bai-dinh-2n1d',
     'Du thuyền Tràng An, chùa Bái Đính và hang Múa.',
     'Hà Nội', 'Ninh Bình', 2, 1, 1890000, 'Xe du lịch', 0, 1, 0,
     'ninh binh - trang an - bai dinh 2n1d ninh binh ha noi nb-2n1d', 3, NOW(6), NOW(6)),

 (12, 'TN-2N1D', 'Tây Ninh - Núi Bà Đen 2N1Đ', 'tay-ninh-nui-ba-den-2n1d',
     'Cáp treo núi Bà Đen, toà thánh Cao Đài và hồ Dầu Tiếng.',
     'TP. Hồ Chí Minh', 'Tây Ninh', 2, 1, 1290000, 'Xe du lịch', 0, 1, 0,
     'tay ninh - nui ba den 2n1d tay ninh tp. ho chi minh tn-2n1d', 3, NOW(6), NOW(6)),

 (13, 'YT-2N1D', 'Quảng Ninh - Yên Tử Hành Hương 2N1Đ', 'quang-ninh-yen-tu-hanh-huong-2n1d',
     'Chùa Đồng Yên Tử, thiền viện Trúc Lâm và khu di tích nhà Trần.',
     'Hà Nội', 'Quảng Ninh', 2, 1, 1690000, 'Xe du lịch', 0, 1, 0,
     'quang ninh - yen tu hanh huong 2n1d quang ninh ha noi yt-2n1d', 3, NOW(6), NOW(6)),

 (14, 'TL-5N4D', 'Thái Lan - Bangkok - Pattaya 5N4Đ', 'thai-lan-bangkok-pattaya-5n4d',
     'Chùa Phật Vàng, chợ nổi Bốn Miền và show Alcazar.',
     'TP. Hồ Chí Minh', 'Thái Lan', 5, 4, 9990000, 'Máy bay', 1, 1, 0,
     'thai lan - bangkok - pattaya 5n4d thai lan tp. ho chi minh tl-5n4d', 4, NOW(6), NOW(6)),

 (15, 'SG-4N3D', 'Singapore - Malaysia 4N3Đ', 'singapore-malaysia-4n3d',
     'Gardens by the Bay, đảo Sentosa và cao nguyên Genting.',
     'TP. Hồ Chí Minh', 'Singapore', 4, 3, 12900000, 'Máy bay', 0, 1, 0,
     'singapore - malaysia 4n3d singapore tp. ho chi minh sg-4n3d', 4, NOW(6), NOW(6)),

 (16, 'HQ-5N4D', 'Hàn Quốc - Seoul - Nami 5N4Đ', 'han-quoc-seoul-nami-5n4d',
     'Đảo Nami, cung Gyeongbok và tháp Namsan.',
     'Hà Nội', 'Hàn Quốc', 5, 4, 16900000, 'Máy bay', 1, 1, 0,
     'han quoc - seoul - nami 5n4d han quoc ha noi hq-5n4d', 4, NOW(6), NOW(6)),

 (17, 'NB-6N5D', 'Nhật Bản - Cung Đường Vàng 6N5Đ', 'nhat-ban-cung-duong-vang-6n5d',
     'Tokyo - Phú Sĩ - Kyoto - Osaka mùa hoa anh đào.',
     'TP. Hồ Chí Minh', 'Nhật Bản', 6, 5, 28900000, 'Máy bay', 0, 1, 0,
     'nhat ban - cung duong vang 6n5d nhat ban tp. ho chi minh nb-6n5d', 4, NOW(6), NOW(6)),

 (18, 'MT-3N2D', 'Miền Tây - Cần Thơ - Cà Mau 3N2Đ', 'mien-tay-can-tho-ca-mau-3n2d',
     'Chợ nổi Cái Răng, rừng tràm Trà Sư và mũi Cà Mau.',
     'TP. Hồ Chí Minh', 'Cần Thơ', 3, 2, 2390000, 'Xe du lịch', 0, 1, 0,
     'mien tay - can tho - ca mau 3n2d can tho tp. ho chi minh mt-3n2d', 5, NOW(6), NOW(6)),

 (19, 'CT-2N1D', 'Cát Tiên - Vườn Quốc Gia 2N1Đ', 'cat-tien-vuon-quoc-gia-2n1d',
     'Đi bộ xuyên rừng, ngắm thú đêm và thăm đảo Tiên.',
     'TP. Hồ Chí Minh', 'Đồng Nai', 2, 1, 1590000, 'Xe du lịch', 0, 1, 0,
     'cat tien - vuon quoc gia 2n1d dong nai tp. ho chi minh ct-2n1d', 5, NOW(6), NOW(6)),

 (20, 'MN-3N2D', 'Mũi Né - Resort Nghỉ Dưỡng 3N2Đ', 'mui-ne-resort-nghi-duong-3n2d',
     'Resort 4 sao sát biển, đồi cát bay và làng chài Mũi Né.',
     'TP. Hồ Chí Minh', 'Phan Thiết', 3, 2, 4290000, 'Xe du lịch', 1, 1, 0,
     'mui ne - resort nghi duong 3n2d phan thiet tp. ho chi minh mn-3n2d', 6, NOW(6), NOW(6));

UPDATE tours SET thumbnail = CASE id
    WHEN 1  THEN '/images/tours/tour01_phu-quoc.jpg'
    WHEN 2  THEN '/images/tours/tour02_nha-trang.jpg'
    WHEN 3  THEN '/images/tours/tour03_con-dao.jpg'
    WHEN 4  THEN '/images/tours/tour04_ha-long.jpg'
    WHEN 5  THEN '/images/tours/tour05_quy-nhon.jpg'
    WHEN 6  THEN '/images/tours/tour06_sa-pa.jpg'
    WHEN 7  THEN '/images/tours/tour07_ha-giang.jpg'
    WHEN 8  THEN '/images/tours/tour08_da-lat.jpg'
    WHEN 9  THEN '/images/tours/tour09_moc-chau.jpg'
    WHEN 10 THEN '/images/tours/tour10_hoi-an.jpg'
    WHEN 11 THEN '/images/tours/tour11_ninh-binh.jpg'
    WHEN 12 THEN '/images/tours/tour12_tay-ninh.jpg'
    WHEN 13 THEN '/images/tours/tour13_quang-ninh.jpg'
    WHEN 14 THEN '/images/tours/tour14_thai-lan.jpg'
    WHEN 15 THEN '/images/tours/tour15_singapore.jpg'
    WHEN 16 THEN '/images/tours/tour16_han-quoc.jpg'
    WHEN 17 THEN '/images/tours/tour17_nhat-ban.jpg'
    WHEN 18 THEN '/images/tours/tour18_mien-tay.jpg'
    WHEN 19 THEN '/images/tours/tour19_cat-tien.jpg'
    WHEN 20 THEN '/images/tours/tour20_mui-ne.jpg'
END;

UPDATE tours
SET description = CONCAT(
        short_description, '\n\n',
        'Hành trình ', duration_days, ' ngày ', duration_nights, ' đêm khởi hành từ ', departure_location,
        ', di chuyển bằng ', LOWER(transportation), '.', '\n',
        'Giá tour đã bao gồm vé tham quan, khách sạn tiêu chuẩn, các bữa ăn theo ',
        'chương trình, hướng dẫn viên suốt tuyến và bảo hiểm du lịch. Giá chưa bao ',
        'gồm chi phí cá nhân, đồ uống và tiền tip cho hướng dẫn viên.');

UPDATE tours t
SET itinerary = (
    SELECT GROUP_CONCAT(
               CONCAT('Ngày ', d.n, ': ',
                      CASE
                          WHEN d.n = 1 THEN
                              CONCAT(t.departure_location, ' - ', t.destination,
                                     '. Khởi hành, nhận phòng và tham quan các điểm gần trung tâm.')
                          WHEN d.n = t.duration_days THEN
                              CONCAT(t.destination, ' - ', t.departure_location,
                                     '. Mua sắm đặc sản, trả phòng và về điểm xuất phát.')
                          ELSE
                              CONCAT('Tham quan các điểm nổi bật của ', t.destination,
                                     ', tự do trải nghiệm ẩm thực địa phương buổi tối.')
                      END)
               ORDER BY d.n SEPARATOR '\n')
    FROM (
        SELECT 1 AS n
        UNION ALL SELECT 2
        UNION ALL SELECT 3
        UNION ALL SELECT 4
        UNION ALL SELECT 5
        UNION ALL SELECT 6
    ) AS d
    WHERE d.n <= t.duration_days
);

INSERT INTO tour_departures (id, tour_id, departure_date, return_date, total_seats,
                             available_seats, price_adult, price_child, active, version,
                             created_at, updated_at)
SELECT (t.id - 1) * 3 + d.thu_tu,
       t.id,
       (CURDATE() + INTERVAL (d.cach_ngay) DAY),
       (CURDATE() + INTERVAL (d.cach_ngay + t.duration_days - 1) DAY),
       d.so_cho,
       d.so_cho,
       ROUND(t.base_price * d.he_so_gia, 2),
       ROUND(t.base_price * d.he_so_gia * 0.7, 2),
       1,
       0,
       NOW(6), NOW(6)
FROM tours t
CROSS JOIN (
    SELECT 1 AS thu_tu, 14 AS cach_ngay, 30 AS so_cho, 1.00 AS he_so_gia
    UNION ALL SELECT 2, 30, 25, 1.05
    UNION ALL SELECT 3, 50, 20, 1.10
) AS d;

UPDATE tour_departures
SET departure_date = (CURDATE() + INTERVAL (-20) DAY),
    return_date = (CURDATE() + INTERVAL (-20 + (SELECT duration_days FROM tours WHERE id = tour_departures.tour_id) - 1) DAY)
WHERE id = 16;

INSERT INTO bookings (id, code, user_id, booking_date, customer_name, customer_email,
                      customer_phone, customer_address, total_amount, promotion_id,
                      discount_amount, status, note,
                      payment_method, deposit_percent, created_at, updated_at)
SELECT b.id,
       CONCAT('TB', DATE_FORMAT(NOW(6) - INTERVAL b.cach_gio HOUR, '%Y%m%d'), b.hau_to),
       u.id,
       NOW(6) - INTERVAL b.cach_gio HOUR,
       u.full_name, u.email, u.phone, u.address,
       0,
       NULL, 0,
       b.trang_thai,
       b.ghi_chu,
       'Chuyển khoản ngân hàng',
       b.coc,
       NOW(6), NOW(6)
FROM (
    SELECT 1 AS id, 2 AS user_id, 12 * 24 AS cach_gio, 'CONFIRMED' AS trang_thai, 'HK4M2P' AS hau_to, CAST(NULL AS CHAR(500)) AS ghi_chu, 30 AS coc
    UNION ALL SELECT 2, 3, 5, 'PENDING', 'QT7B9X', NULL, NULL
    UNION ALL SELECT 3, 4, 40 * 24, 'COMPLETED', 'LM3D8R', NULL, 30
    UNION ALL SELECT 4, 2, 3, 'PENDING', 'VP6K2N', NULL, NULL
    UNION ALL SELECT 5, 3, 20 * 24, 'CANCELLED', 'ZC5H7J', 'Khách báo bận, xin huỷ đơn.', NULL
) AS b
JOIN users u ON u.id = b.user_id;

INSERT INTO booking_details (id, booking_id, departure_id, tour_name_snapshot,
                             num_adults, num_children, unit_price_adult, unit_price_child, subtotal)
SELECT x.id, x.booking_id, x.departure_id, t.name,
       x.nguoi_lon, x.tre_em,
       d.price_adult, d.price_child,
       d.price_adult * x.nguoi_lon + d.price_child * x.tre_em
FROM (
    SELECT 1 AS id, 1 AS booking_id, 1 AS departure_id, 2 AS nguoi_lon, 1 AS tre_em
    UNION ALL SELECT 2, 2, 4, 2, 0
    UNION ALL SELECT 3, 3, 16, 4, 2
    UNION ALL SELECT 4, 4, 25, 2, 2
    UNION ALL SELECT 5, 4, 40, 1, 0
    UNION ALL SELECT 6, 5, 10, 3, 0
) AS x
JOIN tour_departures d ON d.id = x.departure_id
JOIN tours t           ON t.id = d.tour_id;

UPDATE bookings b
JOIN (SELECT booking_id, SUM(subtotal) AS tong
      FROM booking_details
      GROUP BY booking_id) AS x ON x.booking_id = b.id
SET b.total_amount = x.tong;

UPDATE tour_departures d
JOIN (SELECT bd.departure_id, SUM(bd.num_adults + bd.num_children) AS so_khach
      FROM booking_details bd
      JOIN bookings b ON b.id = bd.booking_id
      WHERE b.status <> 'CANCELLED'
      GROUP BY bd.departure_id) AS x ON x.departure_id = d.id
SET d.available_seats = d.total_seats - x.so_khach;

INSERT INTO tour_itineraries (tour_id, day_no, title, description, meals, accommodation)
SELECT t.id,
       n.day_no,
       CASE
           WHEN n.day_no = 1 THEN CONCAT('Khởi hành: ', t.departure_location, ' - ', t.destination)
           WHEN n.day_no = t.duration_days THEN CONCAT('Mua sắm và tiễn khách về ', t.departure_location)
           ELSE CONCAT('Khám phá ', t.destination)
       END,
       CASE
           WHEN n.day_no = 1 THEN 'Xe/máy bay đón khách, làm thủ tục nhận phòng, ăn tối và tự do nghỉ ngơi.'
           WHEN n.day_no = t.duration_days THEN 'Trả phòng, mua đặc sản làm quà, xe đưa ra sân bay hoặc bến xe.'
           ELSE 'Tham quan các điểm nổi bật theo chương trình, buổi chiều tự do tắm biển hoặc nghỉ tại resort.'
       END,
       CASE
           WHEN n.day_no = 1 THEN 'Trưa, Tối'
           WHEN n.day_no = t.duration_days THEN 'Sáng'
           ELSE 'Sáng, Trưa, Tối'
       END,
       CASE
           WHEN n.day_no = t.duration_days THEN 'Kết thúc chương trình'
           ELSE CONCAT('Khách sạn 4 sao tại ', t.destination)
       END
FROM tours t
JOIN (
    SELECT 1 AS day_no
    UNION ALL SELECT 2
    UNION ALL SELECT 3
    UNION ALL SELECT 4
    UNION ALL SELECT 5
) AS n ON n.day_no <= t.duration_days
WHERE t.id <= 3;

INSERT INTO booking_passengers (detail_id, full_name, passenger_type, gender,
                                birth_date, id_number, phone, single_room, note)
SELECT p.detail_id, p.ho_ten, p.loai, p.gioi_tinh,
       CASE WHEN p.tuoi IS NULL THEN NULL
            ELSE (CURDATE() + INTERVAL (-p.tuoi) YEAR) END,
       p.so_giay_to, p.dien_thoai, p.phong_don, p.ghi_chu
FROM (
    SELECT 1 AS detail_id, 'Nguyễn Văn An' AS ho_ten, 'ADULT' AS loai, 'MALE' AS gioi_tinh, 34 AS tuoi, '079201001234' AS so_giay_to, '0901234567' AS dien_thoai, 0 AS phong_don, CAST(NULL AS CHAR(255)) AS ghi_chu
    UNION ALL SELECT 1, 'Trần Thị Bích Ngọc', 'ADULT', 'FEMALE', 32, '079202001235', NULL, 0, NULL
    UNION ALL SELECT 1, 'Nguyễn Bảo Anh', 'CHILD', 'FEMALE', 8, NULL, NULL, 0, 'Bé 8 tuổi, cần ghế riêng trên xe'
    UNION ALL SELECT 2, 'Trần Văn Bình', 'ADULT', 'MALE', 41, '079203001236', '0912345678', 0, NULL
    UNION ALL SELECT 2, 'Lê Thị Hồng', 'ADULT', 'FEMALE', 39, '079204001237', NULL, 0, NULL
    UNION ALL SELECT 3, 'Lê Minh Cường', 'ADULT', 'MALE', 45, '079205001238', '0923456789', 0, NULL
    UNION ALL SELECT 3, 'Phạm Thị Mai', 'ADULT', 'FEMALE', 43, '079206001239', NULL, 0, NULL
    UNION ALL SELECT 3, 'Lê Minh Khang', 'ADULT', 'MALE', 28, '079207001240', NULL, 1, 'Yêu cầu phòng đơn'
    UNION ALL SELECT 3, 'Đặng Thị Kiều Ửng', 'ADULT', 'FEMALE', 26, '079208001241', NULL, 0, 'Ăn chay trường'
    UNION ALL SELECT 3, 'Lê Bảo Ngọc', 'CHILD', 'FEMALE', 10, NULL, NULL, 0, NULL
    UNION ALL SELECT 3, 'Lê Gia Huy', 'CHILD', 'MALE', 6, NULL, NULL, 0, 'Dị ứng hải sản'
    UNION ALL SELECT 4, 'Nguyễn Văn An', 'ADULT', 'MALE', 34, '079201001234', '0901234567', 0, NULL
    UNION ALL SELECT 4, 'Trần Thị Bích Ngọc', 'ADULT', 'FEMALE', 32, '079202001235', NULL, 0, NULL
    UNION ALL SELECT 4, 'Nguyễn Bảo Anh', 'CHILD', 'FEMALE', 8, NULL, NULL, 0, NULL
    UNION ALL SELECT 4, 'Nguyễn Minh Quân', 'CHILD', 'MALE', 5, NULL, NULL, 0, NULL
    UNION ALL SELECT 5, 'Nguyễn Văn An', 'ADULT', 'MALE', 34, '079201001234', '0901234567', 1, 'Đi công tác kết hợp, ở phòng đơn'
    UNION ALL SELECT 6, 'Trần Văn Bình', 'ADULT', 'MALE', 41, '079203001236', '0912345678', 0, NULL
    UNION ALL SELECT 6, 'Lê Thị Hồng', 'ADULT', 'FEMALE', 39, '079204001237', NULL, 0, NULL
    UNION ALL SELECT 6, 'Trần Quốc Toản', 'ADULT', 'MALE', 37, '079209001242', NULL, 0, NULL
) AS p;

INSERT INTO booking_status_history (booking_id, from_status, to_status,
                                    changed_by_id, reason, changed_at)
SELECT b.id, h.tu, h.den, h.nguoi, h.ly_do, (b.booking_date + INTERVAL (h.sau_gio) HOUR)
FROM (
    SELECT 1 AS booking_id, CAST(NULL AS CHAR(20)) AS tu, 'PENDING' AS den, CAST(NULL AS SIGNED) AS nguoi, CAST('Khách đặt tour trên website' AS CHAR(255)) AS ly_do, 0 AS sau_gio
    UNION ALL SELECT 1, 'PENDING', 'CONFIRMED', 1, 'Đã nhận tiền cọc, xác nhận chỗ', 24
    UNION ALL SELECT 2, NULL, 'PENDING', NULL, 'Khách đặt tour trên website', 0
    UNION ALL SELECT 3, NULL, 'PENDING', NULL, 'Khách đặt tour trên website', 0
    UNION ALL SELECT 3, 'PENDING', 'CONFIRMED', 1, 'Đã nhận tiền cọc, xác nhận chỗ', 20
    UNION ALL SELECT 3, 'CONFIRMED', 'COMPLETED', 1, 'Đoàn đã kết thúc chương trình', 96
    UNION ALL SELECT 4, NULL, 'PENDING', NULL, 'Khách đặt tour trên website', 0
    UNION ALL SELECT 5, NULL, 'PENDING', NULL, 'Khách đặt tour trên website', 0
    UNION ALL SELECT 5, 'PENDING', 'CANCELLED', 1, 'Khách báo bận, xin huỷ đơn - đã hoàn tiền', 30
) AS h
JOIN bookings b ON b.id = h.booking_id;

INSERT INTO promotions (id, code, name, description, discount_type, discount_value,
                        max_discount, min_order_amount, usage_limit, usage_limit_per_user,
                        used_count, start_at, end_at, active, created_at, updated_at)
VALUES
 (1, 'HELLO2026', 'Chào hè 2026',
     'Giảm 10% cho đơn từ 5 triệu, tối đa 500.000đ. Mỗi tài khoản dùng một lần.',
     'PERCENT', 10, 500000, 5000000, 100, 1, 1,
     (NOW(6) + INTERVAL (-30) DAY), (NOW(6) + INTERVAL (60) DAY), 1,
     NOW(6), NOW(6)),
 (2, 'SUMMER500', 'Giảm thẳng 500K',
     'Giảm 500.000đ cho đơn từ 10 triệu, không giới hạn số lượt.',
     'AMOUNT', 500000, NULL, 10000000, NULL, 1, 1,
     (NOW(6) + INTERVAL (-15) DAY), (NOW(6) + INTERVAL (45) DAY), 1,
     NOW(6), NOW(6)),
 (3, 'VIP20', 'Ưu đãi khách thân thiết',
     'Giảm 20% tối đa 2 triệu, chỉ phát cho 20 lượt đầu tiên.',
     'PERCENT', 20, 2000000, 15000000, 20, 1, 0,
     (NOW(6) + INTERVAL (-7) DAY), (NOW(6) + INTERVAL (23) DAY), 1,
     NOW(6), NOW(6)),
 (4, 'TET2026', 'Ưu đãi Tết 2026 (đã hết hạn)',
     'Chương trình đã kết thúc - giữ lại để đối chiếu số liệu.',
     'PERCENT', 15, 1000000, 3000000, 50, 1, 0,
     (NOW(6) + INTERVAL (-120) DAY), (NOW(6) + INTERVAL (-60) DAY), 1,
     NOW(6), NOW(6));

INSERT INTO coupon_usages (promotion_id, user_id, booking_id, discount_amount, used_at)
SELECT p.id, b.user_id, b.id,
       CASE WHEN p.discount_type = 'PERCENT'
            THEN CASE WHEN ROUND(b.total_amount * p.discount_value / 100, 0) > p.max_discount
                      THEN p.max_discount
                      ELSE ROUND(b.total_amount * p.discount_value / 100, 0) END
            ELSE p.discount_value END,
       b.booking_date
FROM (
    SELECT 1 AS booking_id, 'HELLO2026' AS ma
    UNION ALL SELECT 3, 'SUMMER500'
) AS x
JOIN bookings   b ON b.id   = x.booking_id
JOIN promotions p ON p.code = x.ma;

UPDATE bookings b
JOIN coupon_usages cu ON cu.booking_id = b.id
SET b.promotion_id    = cu.promotion_id,
    b.discount_amount = cu.discount_amount,
    b.total_amount    = b.total_amount - cu.discount_amount;

-- Thanh toán mẫu (đặt sau khi áp mã giảm giá để số tiền khớp tổng đơn): đơn 1 và 3 là đơn ĐẶT CỌC 30% (khoản cọc + khoản phần còn lại có hạn = ngày đi - 3).
INSERT INTO payments (booking_id, amount, method, status, kind, due_date, txn_ref, paid_at, note,
                      created_at, updated_at)
SELECT b.id,
       CASE WHEN x.loai = 'DEPOSIT' THEN ROUND(b.total_amount * 0.3, -3)
            WHEN x.loai = 'BALANCE' THEN b.total_amount - ROUND(b.total_amount * 0.3, -3)
            ELSE b.total_amount END,
       x.hinh_thuc, x.trang_thai, x.loai,
       CASE WHEN x.loai = 'BALANCE'
            THEN (SELECT MIN(d.departure_date) - INTERVAL 3 DAY
                  FROM booking_details bd JOIN tour_departures d ON d.id = bd.departure_id
                  WHERE bd.booking_id = b.id) END,
       x.ma_gd,
       CASE WHEN x.trang_thai IN ('PAID', 'REFUNDED')
            THEN (b.booking_date + INTERVAL (x.sau_gio) HOUR) END,
       x.ghi_chu,
       NOW(6), NOW(6)
FROM (
    SELECT 1 AS booking_id, 'DEPOSIT' AS loai, 'BANK_TRANSFER' AS hinh_thuc, 'PAID' AS trang_thai, 'VCB2026080100117' AS ma_gd, 2 AS sau_gio, CAST('Đặt cọc 30% khi giữ chỗ' AS CHAR(255)) AS ghi_chu
    UNION ALL SELECT 1, 'BALANCE', 'BANK_TRANSFER', 'PENDING', NULL, 0, 'Phần còn lại, thu trước ngày khởi hành'
    UNION ALL SELECT 2, 'FULL', 'MOMO', 'PENDING', NULL, 0, 'Khách chọn thanh toán qua ví MoMo'
    UNION ALL SELECT 3, 'DEPOSIT', 'BANK_TRANSFER', 'PAID', 'VCB2026070500342', 3, 'Đặt cọc 30%'
    UNION ALL SELECT 3, 'BALANCE', 'CASH', 'PAID', 'PT-2026-0451', 72, 'Trả nốt phần còn lại tại văn phòng'
    UNION ALL SELECT 4, 'FULL', 'BANK_TRANSFER', 'PENDING', NULL, 0, 'Chờ chuyển khoản trước ngày khởi hành'
    UNION ALL SELECT 5, 'FULL', 'BANK_TRANSFER', 'PAID', 'VCB2026071200987', 1, 'Đã thu đủ trước khi khách xin huỷ'
    UNION ALL SELECT 5, 'REFUND', 'BANK_TRANSFER', 'REFUNDED', 'VCB2026071200988', 5, 'Đã hoàn tiền sau khi khách xin huỷ'
) AS x
JOIN bookings b ON b.id = x.booking_id;

UPDATE promotions p
JOIN (SELECT promotion_id, COUNT(*) AS so_luot
      FROM coupon_usages GROUP BY promotion_id) AS x ON x.promotion_id = p.id
SET p.used_count = x.so_luot;

INSERT INTO reviews (tour_id, user_id, booking_id, rating, title, content, approved,
                     admin_reply, replied_at, created_at, updated_at)
SELECT COALESCE(r.tour_id_truc_tiep,
                (SELECT dep.tour_id
                 FROM booking_details bd
                 JOIN tour_departures dep ON dep.id = bd.departure_id
                 WHERE bd.booking_id = r.booking_id
                 LIMIT 1)),
       r.user_id, r.booking_id, r.diem, r.tieu_de, r.noi_dung, r.duyet,
       r.tra_loi,
       CASE WHEN r.tra_loi IS NULL THEN NULL ELSE NOW(6) END,
       NOW(6) - INTERVAL r.cach_ngay DAY, NOW(6)
FROM (
    SELECT CAST(NULL AS SIGNED) AS tour_id_truc_tiep, 3 AS booking_id, 4 AS user_id, 5 AS diem, CAST('Chuyến đi trọn vẹn' AS CHAR(200)) AS tieu_de, 'Hướng dẫn viên nhiệt tình, lịch trình hợp lý, khách sạn sạch sẽ. Gia đình tôi rất hài lòng.' AS noi_dung, 1 AS duyet, CAST('Cảm ơn anh Cường đã tin tưởng, hẹn gặp lại gia đình mình!' AS CHAR(1000)) AS tra_loi, 3 AS cach_ngay
    UNION ALL SELECT 1, NULL, 2, 5, 'Biển đẹp, đồ ăn ngon', 'Hòn Thơm nước trong vắt, buổi chiều ngắm hoàng hôn ở Sunset Sanato rất đáng tiền.', 1, NULL, 12
    UNION ALL SELECT 1, NULL, 3, 4, 'Đáng đi nhưng hơi gấp', 'Lịch trình ngày thứ hai khá dày, nên bớt một điểm để có thời gian nghỉ.', 1, NULL, 20
    UNION ALL SELECT 4, NULL, 3, 4, 'Nha Trang vui', 'Đảo đẹp, hải sản tươi. Xe đưa đón đúng giờ, tài xế thân thiện.', 1, NULL, 25
    UNION ALL SELECT 10, NULL, 2, 3, 'Ổn nhưng khách sạn cũ', 'Chương trình tham quan tốt, riêng phòng nghỉ hơi xuống cấp so với ảnh quảng cáo.', 0, NULL, 1
) AS r;

INSERT INTO contact_messages (full_name, email, phone, subject, content, status,
                              tour_id, handled_by_id, reply_note, handled_at,
                              created_at, updated_at)
SELECT c.ho_ten, c.email, c.dien_thoai, c.tieu_de, c.noi_dung, c.trang_thai,
       c.tour_id, c.nguoi_xu_ly, c.tra_loi,
       CASE WHEN c.nguoi_xu_ly IS NULL THEN NULL
            ELSE (NOW(6) + INTERVAL (-c.cach_ngay + 1) DAY) END,
       (NOW(6) + INTERVAL (-c.cach_ngay) DAY), NOW(6)
FROM (
    SELECT 'Phạm Thu Hà' AS ho_ten, 'thuha.pham@gmail.com' AS email, '0934567890' AS dien_thoai, 'Hỏi lịch khởi hành tháng sau' AS tieu_de, 'Cho mình hỏi tour Phú Quốc còn chỗ ngày 20 tháng sau không, đoàn mình 6 người lớn.' AS noi_dung, 'NEW' AS trang_thai, CAST(1 AS SIGNED) AS tour_id, CAST(NULL AS SIGNED) AS nguoi_xu_ly, CAST(NULL AS CHAR(1000)) AS tra_loi, 1 AS cach_ngay
    UNION ALL SELECT 'Võ Thanh Tùng', 'tung.vo@company.vn', '0945678901', 'Đặt tour cho công ty 30 người', 'Công ty mình muốn tổ chức team building 30 người trong 3 ngày, nhờ bên bạn báo giá giúp.', 'NEW', NULL, NULL, NULL, 2
    UNION ALL SELECT 'Ngô Thị Lan', 'lan.ngo@gmail.com', NULL, 'Đổi ngày khởi hành', 'Mình đã đặt tour nhưng có việc đột xuất, muốn dời sang tuần sau có được không?', 'IN_PROGRESS', NULL, 1, NULL, 3
    UNION ALL SELECT 'Đỗ Minh Khoa', 'khoa.do@gmail.com', '0956789012', 'Góp ý về website', 'Phần tìm kiếm gõ không dấu vẫn ra đúng kết quả, rất tiện. Cảm ơn nhóm phát triển.', 'RESOLVED', NULL, 1, 'Đã cảm ơn khách qua email.', 8
) AS c;

INSERT INTO password_reset_tokens (user_id, token, expires_at, used_at, created_at, updated_at)
VALUES
 (2, 'seed-token-da-su-dung-0000000000000001',
     ((NOW(6) + INTERVAL (-5) DAY) + INTERVAL (-30) MINUTE),
     ((NOW(6) + INTERVAL (-5) DAY) + INTERVAL (-50) MINUTE),
     (NOW(6) + INTERVAL (-5) DAY), NOW(6)),
 (3, 'seed-token-het-han-000000000000000002',
     (NOW(6) + INTERVAL (-2) DAY), NULL,
     (NOW(6) + INTERVAL (-2) DAY), NOW(6));

SELECT 'Người dùng'      AS bang, COUNT(*) AS so_dong FROM users
UNION ALL SELECT 'Danh mục',        COUNT(*) FROM tour_categories
UNION ALL SELECT 'Tour',            COUNT(*) FROM tours
UNION ALL SELECT 'Đợt khởi hành',   COUNT(*) FROM tour_departures
UNION ALL SELECT 'Đơn đặt tour',    COUNT(*) FROM bookings
UNION ALL SELECT 'Chi tiết đơn',    COUNT(*) FROM booking_details
UNION ALL SELECT 'Lịch trình ngày', COUNT(*) FROM tour_itineraries
UNION ALL SELECT 'Hành khách',      COUNT(*) FROM booking_passengers
UNION ALL SELECT 'Thanh toán',      COUNT(*) FROM payments
UNION ALL SELECT 'Lịch sử đơn',     COUNT(*) FROM booking_status_history
UNION ALL SELECT 'Khuyến mãi',      COUNT(*) FROM promotions
UNION ALL SELECT 'Lượt dùng mã',    COUNT(*) FROM coupon_usages
UNION ALL SELECT 'Đánh giá',        COUNT(*) FROM reviews
UNION ALL SELECT 'Liên hệ',         COUNT(*) FROM contact_messages
UNION ALL SELECT 'Vé đổi mật khẩu', COUNT(*) FROM password_reset_tokens;

SELECT bd.id AS dong_chi_tiet_lech
FROM booking_details bd
LEFT JOIN (SELECT detail_id,
                  SUM(CASE WHEN passenger_type = 'ADULT' THEN 1 ELSE 0 END) AS nguoi_lon,
                  SUM(CASE WHEN passenger_type = 'CHILD' THEN 1 ELSE 0 END) AS tre_em
           FROM booking_passengers GROUP BY detail_id) p ON p.detail_id = bd.id
WHERE IFNULL(p.nguoi_lon, 0) <> bd.num_adults
   OR IFNULL(p.tre_em, 0)    <> bd.num_children;

SELECT name, destination FROM tours ORDER BY id LIMIT 3;

SELECT COUNT(*) AS tim_da_lat  FROM tours WHERE search_text LIKE '%da lat%';

SELECT COUNT(*) AS tim_phu_quoc FROM tours WHERE search_text LIKE '%phu quoc%';

SELECT id, total_seats, available_seats
FROM tour_departures
WHERE available_seats < total_seats
ORDER BY id;
