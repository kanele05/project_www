# TourBooking - Website đặt tour du lịch

Đồ án môn **Lập trình WWW (Java)** - Trường Đại học Công nghiệp TP.HCM (IUH).

Website đặt tour song ngữ (Việt / Anh) xây dựng bằng Spring Boot, Thymeleaf và MariaDB. Khách tìm tour, chọn lịch khởi hành, đặt chỗ, thanh toán (trả đủ hoặc đặt cọc) và đánh giá; quản trị viên quản lý tour, lịch khởi hành, đơn đặt, hoàn tiền, khuyến mãi và xem thống kê. Phần trí tuệ nhân tạo (Spring AI + Google Gemini) là **tuỳ chọn**: tìm tour theo ý nghĩa câu hỏi, gợi ý tour tương tự và trợ lý chat biết gọi công cụ. Không có khoá API thì phần AI tự tắt, các chức năng còn lại vẫn chạy đầy đủ.

## Mục lục

- [Tính năng](#tính-năng)
- [Công nghệ](#công-nghệ)
- [Cài đặt và chạy (IntelliJ IDEA + HeidiSQL)](#cài-đặt-và-chạy-intellij-idea--heidisql)
- [Cấu hình tuỳ chọn (biến môi trường)](#cấu-hình-tuỳ-chọn-biến-môi-trường)
- [Sự cố thường gặp](#sự-cố-thường-gặp)
- [Chạy kiểm thử](#chạy-kiểm-thử)
- [Tài liệu API (Swagger) và Postman](#tài-liệu-api-swagger-và-postman)
- [Kiến trúc và cấu trúc thư mục](#kiến-trúc-và-cấu-trúc-thư-mục)

## Tính năng

**Khách hàng**
- Xem và lọc tour theo danh mục, điểm đến, giá, sắp xếp; tìm theo từ khoá hoặc bằng câu tự nhiên ("biển yên tĩnh cho gia đình dưới 5 triệu").
- Trang chi tiết tour: lịch trình từng ngày, ảnh, các lịch khởi hành còn chỗ, đánh giá đã duyệt.
- Giỏ hàng, thanh toán kèm danh sách hành khách, mã khuyến mãi.
- **Đặt cọc 30%** khi lịch đi sớm nhất còn từ 10 ngày trở lên; phần còn lại trả trước ngày đi 3 ngày (được nhắc qua thư), quá hạn thì đơn bị huỷ và mất cọc. Khách có thể trả phần còn lại sớm bất cứ lúc nào.
- **Tour chắc chắn khởi hành (gom khách)**: lịch có số khách tối thiểu hiển thị thanh tiến độ "đã đặt / tối thiểu", **tự cập nhật trực tiếp** (Server-Sent Events) khi có người đặt; đủ khách thì lịch được chốt, tới hạn chốt mà thiếu khách thì đơn được huỷ và hoàn 100%.
- Tài khoản: lịch sử và chi tiết đơn, tự huỷ đơn theo chính sách hoàn tiền, hồ sơ, đổi mật khẩu, đánh giá tour đã đi.
- Đăng ký (có thư chào mừng), đăng nhập, chuyển ngôn ngữ Việt / Anh.

**Quản trị viên**
- Trang tổng quan có biểu đồ doanh thu, đơn sắp tới hạn trả, lịch sắp tới hạn chốt; trang phân tích hành vi người dùng.
- Quản lý tour (tải ảnh), danh mục, lịch khởi hành (đặt ngưỡng gom khách), khuyến mãi, tài khoản.
- Quản lý đơn: xác nhận, hoàn thành, huỷ (tự hoàn khoản đã thu), đánh dấu đã thu từng khoản (cọc / phần còn lại).
- Nút "Chạy kiểm tra hạn chốt ngay" và "Chạy kiểm tra hạn thanh toán ngay" (bình thường hệ thống tự kiểm tra mỗi 15 phút).
- Duyệt đánh giá, hộp thư liên hệ, trang quản lý AI (lập chỉ mục lại kho vector).

**Trí tuệ nhân tạo (tuỳ chọn)**

| Chức năng | Cách hoạt động |
|---|---|
| Tìm kiếm ngữ nghĩa | Mỗi tour được nhúng thành vector bằng `gemini-embedding-001` và lưu trong bảng `vector_store` (kiểu `VECTOR` của MariaDB). Câu hỏi được nhúng rồi so khớp, kèm bộ lọc giá / danh mục tách từ câu. Không có AI thì lùi về tìm theo từ khoá. |
| Tour tương tự, "Có thể bạn thích" | Láng giềng gần nhất trong kho vector, trộn thêm độ phổ biến từ hành vi người dùng. Không có AI thì lấy tour cùng danh mục. |
| Trợ lý chat (RAG + gọi công cụ) | Spring AI `ChatClient`, nhớ 20 tin nhắn gần nhất, lấy 4 tour liên quan nhất làm ngữ cảnh, và gọi công cụ `searchTours`, `getDepartures` (kèm tiến độ gom khách và điều kiện đặt cọc), `addToCart`. Chatbot **không** thanh toán thay khách. |

## Công nghệ

| Hạng mục | Công nghệ |
|---|---|
| Ngôn ngữ | Java 21 |
| Framework | Spring Boot 3.5.16 (Web MVC, Data JPA, Security, Validation, Mail) |
| AI | Spring AI 1.1.8 (Google GenAI cho chat, điểm truy cập tương thích OpenAI cho embedding, MariaDB Vector Store) |
| Giao diện | Thymeleaf, Bootstrap 5.3, Bootstrap Icons, jQuery |
| Cơ sở dữ liệu | MariaDB **11.7 trở lên** (nhóm dùng 12.2); Hibernate `ddl-auto=validate` |
| Build | Maven (có sẵn Maven Wrapper), Lombok |
| Kiểm thử | JUnit 5, Spring Boot Test, H2 chế độ MariaDB |
| Tài liệu API | springdoc-openapi 2.10 (OpenAPI 3, Swagger UI), Postman collection |

## Cài đặt và chạy (IntelliJ IDEA + HeidiSQL)

### Bước 1. Chuẩn bị phần mềm

| Phần mềm | Ghi chú |
|---|---|
| **MariaDB Server 11.7 trở lên** | Tải ở https://mariadb.org/download. Bản 11.7 mới có kiểu `VECTOR` mà bảng kho vector cần. Khi cài, **nhớ mật khẩu `root`**, giữ cổng **3306**. Bộ cài Windows có sẵn tuỳ chọn cài kèm **HeidiSQL**. |
| **HeidiSQL** | Nếu chưa cài kèm MariaDB: https://www.heidisql.com/download.php |
| **IntelliJ IDEA** | Bản Community hay Ultimate đều được. |
| **JDK 21 trở lên** | Không cần cài trước: IntelliJ tải được ở bước 3. |
| **Git** | Để IntelliJ tải mã nguồn từ GitHub. |

### Bước 2. Dựng cơ sở dữ liệu bằng HeidiSQL

Chỉ cần chạy **2 file**: `01_create_database.sql` rồi `02_setup.sql`. Tải mã nguồn về trước (bước 3, mục 1) để có thư mục `database/`.

1. Mở HeidiSQL, bấm **New** (góc dưới bên trái) để tạo phiên kết nối mới:
   - **Network type**: `MariaDB or MySQL (TCP/IP)`
   - **Hostname / IP**: `127.0.0.1`
   - **User**: `root` - **Password**: mật khẩu root đã đặt khi cài MariaDB
   - **Port**: `3306`
   - Bấm **Open**.
2. Vào **File → Load SQL file...**, chọn `database/01_create_database.sql`. Ở ô **Encoding** của hộp thoại chọn **UTF-8** (để tiếng Việt không bị lỗi), bấm **Open**.
3. Bấm nút **Execute SQL** (hình tam giác ▶ màu xanh) hoặc phím **F9**. Script tạo cơ sở dữ liệu `TourBookingDB` và tài khoản `tourapp`. Mật khẩu của `tourapp` trong script đã khớp sẵn với `application.properties`, **không cần sửa gì**.
4. Làm tương tự với `database/02_setup.sql` (Load SQL file → UTF-8 → F9). Script xoá bảng cũ nếu có, tạo 18 bảng và đổ dữ liệu mẫu: 4 tài khoản, 6 danh mục, 20 tour, 60 lịch khởi hành và vài đơn mẫu.
5. Bấm **F5** ở cột bên trái: thấy `TourBookingDB` với 18 bảng là xong.

> Muốn làm mới dữ liệu về như ban đầu thì chạy lại `02_setup.sql` (sẽ **mất hết** dữ liệu đang có).

Các file còn lại trong `database/` (không bắt buộc):

| File | Dùng khi nào |
|---|---|
| `03_demo.sql` | Dữ liệu demo cho hai chức năng gom khách và đặt cọc. Chạy lại ngay trước buổi demo. |
| `04_sample_queries.sql` | Truy vấn minh hoạ cho báo cáo (không đổi dữ liệu), kể cả truy vấn kho vector. |
| `05_upgrade_existing_db.sql` | Chỉ cho ai đang có CSDL từ phiên bản cũ mà muốn giữ dữ liệu: thêm bảng / cột còn thiếu. |

### Bước 3. Mở và chạy dự án bằng IntelliJ IDEA

1. **Tải mã nguồn**: ở màn hình chào của IntelliJ chọn **Get from VCS** (hoặc **File → New → Project from Version Control...**), dán `https://github.com/kanele05/project_www.git`, bấm **Clone**. Khi được hỏi, chọn **Trust Project**.
2. **Chờ Maven tải thư viện**: IntelliJ tự nhận đây là dự án Maven (thanh tiến trình ở góc dưới). Nếu không tự chạy, mở cửa sổ **Maven** (bên phải) và bấm **Reload All Maven Projects** (biểu tượng hai mũi tên xoay vòng).
3. **Chọn JDK**: **File → Project Structure... → Project → SDK**. Chọn một JDK 21 trở lên; chưa có thì chọn **Download JDK...** (ví dụ Amazon Corretto 21), bấm **OK**.
4. **Bật Lombok**: **File → Settings → Build, Execution, Deployment → Compiler → Annotation Processors**, tích **Enable annotation processing**. (IntelliJ cũng thường hiện thông báo hỏi bật, bấm **Enable** là được.)
5. **Chạy ứng dụng**: mở `src/main/java/vn/edu/iuh/fit/tourbooking/TourBookingApplication.java`, bấm nút ▶ màu xanh cạnh dòng `public class TourBookingApplication`, chọn **Run 'TourBookingApplication'**.
6. Chờ cửa sổ **Run** in dòng `Started TourBookingApplication`, rồi mở trình duyệt: **http://localhost:8081**

### Bước 4. Đăng nhập bằng tài khoản mẫu

Mật khẩu của mọi tài khoản mẫu đều là **`123456`**.

| Email | Vai trò |
|---|---|
| `admin@tourbooking.vn` | Quản trị viên (vào trang quản trị ở `/admin`) |
| `khanglehoang2602@gmail.com` | Khách hàng - Nguyễn Văn An |
| `khanglehoang2602+binh@gmail.com` | Khách hàng - Trần Thị Bình |
| `cuong.le@gmail.com` | Khách hàng - Lê Quốc Cường |

> Hai tài khoản An và Bình dùng hộp thư thật của nhóm để nhận thư demo (Gmail bỏ qua phần sau dấu `+`, nên cả hai cùng về một hộp thư).

## Cấu hình tuỳ chọn (biến môi trường)

Không đặt gì thì ứng dụng vẫn chạy: AI tắt, thư điện tử chỉ in ra cửa sổ Run thay vì gửi thật.

Cách đặt trong IntelliJ: **Run → Edit Configurations... → TourBookingApplication → Environment variables**, nhập dạng `TEN=giá_trị`, các biến cách nhau bằng dấu `;`. Ví dụ:

```
GEMINI_API_KEY=khoá_của_bạn;APP_MAIL_MODE=smtp;MAIL_USERNAME=ban@gmail.com;MAIL_PASSWORD=mật_khẩu_ứng_dụng
```

| Biến | Ý nghĩa |
|---|---|
| `GEMINI_API_KEY` | Khoá Gemini miễn phí ở https://aistudio.google.com/apikey. Có khoá thì bật tìm kiếm ngữ nghĩa, gợi ý và trợ lý chat; lần đầu chạy, ứng dụng tự lập chỉ mục 20 tour. |
| `AI_CHAT_MODEL` | Đổi mô hình chat (mặc định `gemini-3.5-flash-lite`). |
| `APP_MAIL_MODE=smtp` | Gửi thư thật qua SMTP (mặc định `console`: chỉ in thư ra log). |
| `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | Tài khoản gửi thư. Với Gmail, `MAIL_PASSWORD` là **mật khẩu ứng dụng** (App Password), không phải mật khẩu đăng nhập. |
| `SCHEDULER_AUTO_RUN=false` | Tắt việc tự kiểm tra hạn chốt / hạn thanh toán mỗi 15 phút; khi đó chỉ chạy khi bấm nút trong trang quản trị. Dùng khi demo. |
| `PORT` | Đổi cổng web (mặc định `8081`). |
| `DB_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Đổi CSDL / tài khoản CSDL nếu không dùng mặc định. |

## Sự cố thường gặp

| Hiện tượng | Cách xử lý |
|---|---|
| `Access denied for user 'tourapp'` | Chưa chạy `01_create_database.sql`, hoặc chạy bằng tài khoản không phải `root`. |
| `Schema-validation: missing table` / `missing column` | Chưa chạy `02_setup.sql`, hoặc CSDL từ phiên bản cũ: chạy `05_upgrade_existing_db.sql` (giữ dữ liệu) hoặc chạy lại `02_setup.sql` (làm mới). |
| Lỗi cú pháp ở `VECTOR` khi chạy `02_setup.sql` | MariaDB cũ hơn 11.7, cần nâng cấp. |
| Tiếng Việt trong dữ liệu bị lỗi font | Lúc **Load SQL file** chưa chọn Encoding **UTF-8**. Chạy lại `02_setup.sql` với UTF-8. |
| Lỗi biên dịch kiểu `cannot find symbol getXxx()` | Chưa bật **Enable annotation processing** (Lombok), xem bước 3 mục 4. |
| `Port 8081 was already in use` | Đang có một bản ứng dụng khác chạy: tắt nó (nút ■ ở cửa sổ Run) hoặc đặt biến `PORT`. |

<details>
<summary>Chạy bằng dòng lệnh (không dùng IntelliJ / HeidiSQL)</summary>

```bash
mariadb -uroot -p --default-character-set=utf8mb4 < database/01_create_database.sql
mariadb -utourapp -p --default-character-set=utf8mb4 < database/02_setup.sql
./mvnw spring-boot:run
```

Trên PowerShell, nạp file SQL bằng `Get-Content database\02_setup.sql -Encoding UTF8 | mariadb -utourapp -p --default-character-set=utf8mb4`.
</details>

## Chạy kiểm thử

Kiểm thử **không cần MariaDB và không cần khoá API**: chạy trên H2 (chế độ MariaDB) và một máy chủ Gemini giả.

- Trong IntelliJ: nhấp phải thư mục `src/test/java` → **Run 'All Tests'**.
- Hoặc dòng lệnh: `./mvnw test`

Bộ kiểm thử gồm 129 ca: tách giá từ câu hỏi, lập chỉ mục và tìm vector, vòng gọi công cụ của chatbot, gợi ý, theo dõi hành vi, gom khách, đặt cọc, ngôn ngữ thư điện tử, và kiểm thử toàn ứng dụng khi bật / tắt AI.

## Tài liệu API (Swagger) và Postman

Các endpoint REST `/api/**` (giỏ hàng, tìm tour, gom khách, khuyến mãi, chat, thống kê và xoá trong khu quản trị) được mô tả bằng OpenAPI 3.

**Mở Swagger UI:** chạy app rồi vào <http://localhost:8081/swagger-ui.html> (đặc tả JSON ở <http://localhost:8081/v3/api-docs>). Trang này công khai, chỉ liệt kê các endpoint `/api/**`. Muốn bấm **Try it out** cho API cần quyền: đăng nhập ở `/login` trong cùng trình duyệt; với POST / PUT / DELETE, bấm **Authorize** và dán mã CSRF vào ô `X-CSRF-TOKEN` (lấy ở thẻ `<meta name="_csrf">` của trang bất kỳ, xem bằng Ctrl+U).

**Chạy bộ kiểm thử Postman** (thư mục `postman/`, 97 request, mỗi endpoint có ca thành công và ca lỗi 400 / 401 / 403 / 404 / 409, request nào cũng có test kiểm mã trạng thái):

1. Mở Postman → **Import** → chọn cả hai file `postman/TourBooking.postman_collection.json` và `postman/TourBooking.local.postman_environment.json`.
2. Góc trên bên phải chọn environment **TourBooking - local** (`baseUrl = http://localhost:8081`; app chạy cổng khác thì sửa ở đây).
3. Nhấp phải collection **TourBooking REST API** → **Run collection** → **Run**. Phải chạy cả collection theo thứ tự, vì các request dùng chung cookie đăng nhập và các biến `csrfToken`, `tourId`, `departureId`.

Hoặc chạy bằng dòng lệnh với Newman (cần Node.js):

```bash
npx newman run postman/TourBooking.postman_collection.json -e postman/TourBooking.local.postman_environment.json
```

Collection cần app đang chạy với dữ liệu mẫu (`database/02_setup.sql`). Ca xoá thành công chỉ xoá bản ghi **tạm** do chính collection vừa tạo, nên chạy trên CSDL demo không mất dữ liệu. Ca "Hỏi trợ lý" chấp nhận 200 (có `GEMINI_API_KEY`) hoặc 503 (AI tắt).

## Kiến trúc và cấu trúc thư mục

```
HTTP -> Controller (web / admin / api) -> Service -> Repository (Spring Data JPA) -> MariaDB
                                           |-> ai/ (embedding, kho vector, chat, công cụ)
                                           |-> sự kiện: gửi thư sau commit, lập chỉ mục lại khi tour đổi, đẩy SSE khi số chỗ đổi
```

- Mọi quy tắc nghiệp vụ nằm ở tầng service bằng Java; CSDL chỉ có khoá chính / khoá ngoại (không CHECK, Function, Stored Procedure, Trigger).
- Phân quyền bằng Spring Security (`CUSTOMER`, `ADMIN`); `/admin/**` chỉ dành cho quản trị viên, thanh toán và trang tài khoản cần đăng nhập.
- **Trạng thái đơn**: `PENDING → CONFIRMED | CANCELLED`, `CONFIRMED → COMPLETED | CANCELLED`; mọi lần đổi được ghi vào `booking_status_history`.
- **Khoá bi quan** (`SELECT ... FOR UPDATE`) trên lịch khởi hành, đơn và mã khuyến mãi khi giữ chỗ, đổi trạng thái hay dùng mã, nên hai yêu cầu đồng thời không thể bán quá số chỗ hay dùng trùng mã.
- **Bộ hẹn giờ** (mỗi 15 phút): huỷ đơn chờ thanh toán quá 24 giờ, chốt / huỷ lịch gom khách tới hạn, nhắc và huỷ đơn quá hạn trả phần còn lại. Mỗi đơn chỉ được nhắc tối đa 2 lần.
- Enum lưu qua `AttributeConverter` riêng (không sinh ràng buộc CHECK); thư điện tử luôn bằng tiếng Việt, gửi sau khi giao dịch commit.

```
postman/                  Postman collection + environment kiểm thử các API /api/**
database/                 Script MariaDB: 01 tạo CSDL + tài khoản, 02 dựng mới (cấu trúc + dữ liệu), 03 dữ liệu demo,
                          04 truy vấn minh hoạ, 05 nâng cấp CSDL cũ
src/main/java/vn/edu/iuh/fit/tourbooking/
  ai/                     Embedding, kho vector, tìm kiếm ngữ nghĩa, dịch vụ chat, công cụ của chatbot
  config/                 Bảo mật, đa ngôn ngữ, cấu hình AI, thuộc tính ứng dụng, dữ liệu mẫu
  controller/             web/ (khách), admin/ (quản trị), api/ (REST, AJAX, SSE)
  dto/                    Form và DTO hiển thị
  entity/                 Thực thể JPA, enum, bộ chuyển đổi
  event/                  Sự kiện nội bộ (thư, lập chỉ mục, số chỗ thay đổi)
  exception/              Ngoại lệ nghiệp vụ và xử lý lỗi chung
  mapper/                 Chuyển thực thể sang DTO
  repository/             Spring Data repository
  security/               UserDetails, xử lý đăng nhập
  service/                Nghiệp vụ: đặt tour, thanh toán, gom khách, khuyến mãi, thống kê, thư, bộ hẹn giờ
  session/                Giỏ hàng theo phiên
  util/ validation/       Tiện ích, giới hạn tần suất, kiểm tra dữ liệu tự viết
src/main/resources/       application.properties, câu chữ vi / en, template Thymeleaf, CSS / JS / ảnh
src/test/                 Kiểm thử JUnit, máy chủ Gemini giả, cấu hình H2
```
