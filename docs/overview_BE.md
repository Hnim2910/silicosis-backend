# SilicoCare Backend — Tài liệu tổng quan

> **Dành cho:** người mới đọc dự án (thành viên mới, giảng viên, hội đồng). Đọc khoảng 30 phút là nắm được backend làm
> gì, dữ liệu lưu ra sao, chạy và kiểm thử thế nào.
> **Phạm vi:** backend Spring Boot, service AI (`predict/`), cơ sở dữ liệu và chức năng hệ thống phía server. Giao diện
> web có tài liệu riêng ([overview_FE.md](https://github.com/Hnim2910/sillicosis-web/blob/main/docs/overview_FE.md)).
> Việc huấn luyện, đánh giá và lựa chọn mô hình AI nằm ở repo nghiên cứu
> [DO-AN-TOT-NGHIEP-E22-T02](https://github.com/Do-Trung-Quan/DO-AN-TOT-NGHIEP-E22-T02); ở đây chỉ mô tả **cách backend
> tích hợp** mô hình.
> **Cập nhật:** 12/2026, đối chiếu với mã nguồn nhánh `main` (migration V1–V10). Code thay đổi thì **code là nguồn
> đúng**; hãy sửa lại tài liệu này.

**Muốn chạy thử ngay:** xem [README.md](../README.md) ở thư mục gốc (Docker Compose một lệnh).

Tài liệu chi tiết đi kèm: [api-auth.md](api-auth.md) (xác thực, người dùng, quản trị, thống kê, định dạng lỗi),
[api-predictions.md](api-predictions.md) (lượt chẩn đoán), [bao-cao-truong-dau-vao-pg.md](bao-cao-truong-dau-vao-pg.md)
(thuộc tính lâm sàng đầu vào của mô hình), [silicocare.dbml](silicocare.dbml) (sơ đồ cơ sở dữ liệu, dán vào
<https://dbdiagram.io> để xem), [../predict/README.md](../predict/README.md) (service AI).

## Mục lục

1. [Giới thiệu hệ thống](#1-giới-thiệu-hệ-thống)
2. [Công nghệ phía backend và lưu trữ](#2-công-nghệ-phía-backend-và-lưu-trữ)
3. [Tích hợp mô hình AI](#3-tích-hợp-mô-hình-ai-phía-backend)
4. [Tổng quan nghiệp vụ](#4-tổng-quan-nghiệp-vụ)
5. [Yêu cầu chức năng](#5-yêu-cầu-chức-năng)
6. [Yêu cầu phi chức năng](#6-yêu-cầu-phi-chức-năng)
7. [Biểu đồ lớp](#7-biểu-đồ-lớp)
8. [Biểu đồ tuần tự](#8-biểu-đồ-tuần-tự)
9. [Thiết kế cơ sở dữ liệu](#9-thiết-kế-cơ-sở-dữ-liệu)
10. [Kiến trúc và môi trường triển khai](#10-kiến-trúc-và-môi-trường-triển-khai)
11. [Thử nghiệm và đánh giá](#11-thử-nghiệm-và-đánh-giá)
12. [Hạn chế và hướng phát triển](#12-hạn-chế-và-hướng-phát-triển)
13. [Quy ước khi đóng góp](#13-quy-ước-khi-đóng-góp)
14. [Tài liệu tham khảo](#14-tài-liệu-tham-khảo)

Mục [Ký hiệu và thuật ngữ](#0-ký-hiệu-và-thuật-ngữ) ngay bên dưới giải thích các từ dùng xuyên suốt tài liệu.

Các sơ đồ viết bằng **Mermaid** (xem được trên GitHub, VS Code có extension Mermaid, hoặc dán vào
<https://mermaid.live> để xuất ảnh PNG/SVG).

---

## 0. Ký hiệu và thuật ngữ

| Thuật ngữ | Nghĩa trong dự án |
|---|---|
| **Lượt chẩn đoán** (*prediction*) | Một lần người dùng gửi thông tin lâm sàng (có thể kèm phim) và nhận kết quả; một dòng bảng `predictions` |
| **Lâm sàng** (`lamSang`) | Bộ giá trị `{tên_cột: giá_trị}` mô tả bệnh nhân ở lần khám: nghề nghiệp, hút thuốc, triệu chứng, chức năng hô hấp, khám phổi… |
| **Tiểu sử** (`tieuSu`) | Phần thông tin ít thay đổi (nghề nghiệp, phơi nhiễm, hút thuốc, tiền sử) lưu trong hồ sơ để điền sẵn |
| **Mô hình PG** (PG-noctx) | Mô hình AI chẩn đoán của nhóm ML (Graph Transformer 6 vùng ảnh + 6 nhóm lâm sàng), bản không dùng tỉnh |
| `xacSuat` | Xác suất đã hiệu chỉnh mà mô hình trả, 0–1 (web gọi là "Tỷ lệ rủi ro mắc bệnh") |
| `nguong` | Ngưỡng sàng lọc theo nhóm: 0,1627 (có phim), 0,0631 (không phim) |
| `baoNguyCo` | Nhãn: `true` = "Có nguy cơ" (`xacSuat ≥ nguong`), `false` = "Nguy cơ thấp" |
| `SUCCESS` / `FAILED` | Trạng thái lượt: có kết quả / mô hình quá thời gian chờ (web hiện "Bị lỗi", thử lại được) |
| **Xoá mềm** | Đặt `deleted_at`, không xoá dòng; dữ liệu bị ẩn khỏi mọi API |
| **Access token / Refresh token** | JWT ngắn hạn (15 phút) để gọi API / chuỗi ngẫu nhiên dài hạn (7 ngày) để lấy access token mới |
| **OTP** | Mã 6 số gửi qua email khi quên mật khẩu |
| **Mã bệnh nhân** | `BN-000001`…, cấp cho mỗi tài khoản `USER`, không đổi, không dùng lại |
| `USER` / `ADMIN` | Vai trò bệnh nhân / quản trị viên (web hiển thị `patient` / `admin`) |
| DTO | *Data Transfer Object*: đối tượng vào/ra API, tách khỏi entity |
| JPA, Flyway, JSONB | Ánh xạ đối tượng–quan hệ; công cụ quản lý phiên bản schema; kiểu JSON nhị phân của PostgreSQL |
| SMTP, EXIF | Giao thức gửi mail; siêu dữ liệu nhúng trong ảnh (máy chụp, GPS…) |

## 1. Giới thiệu hệ thống

**Bệnh bụi phổi silic** là bệnh nghề nghiệp do hít phải bụi silic (khai thác, nghiền, mài đá, xây dựng…). Bệnh tiến triển
âm thầm, khó phát hiện sớm nếu không khám định kỳ và đọc phim X-quang chuyên khoa.

**SilicoCare** là hệ thống **hỗ trợ sàng lọc** bệnh này:

- Bệnh nhân nhập thông tin lâm sàng, có thể kèm **phim X-quang ngực thẳng**.
- Backend gọi **mô hình PG** để lấy xác suất, ngưỡng và nhãn "Có nguy cơ" / "Nguy cơ thấp", rồi lưu thành một lượt
  chẩn đoán để theo dõi theo thời gian và xuất phiếu kết quả PDF (PDF do web tạo).
- Quản trị viên quản lý tài khoản và xem thống kê hệ thống, **không** xem được dữ liệu y tế.

> ⚠️ Công cụ **sàng lọc thử nghiệm**, không thay thế chẩn đoán của bác sĩ. Không dùng chữ "dương tính" / "âm tính".

**Vai trò** (`user/Role.java`):

| Vai trò | Là ai | Làm được gì |
|---|---|---|
| **Bệnh nhân** (`USER`) | Người lao động có nguy cơ phơi nhiễm. Mỗi tài khoản `USER` **chính là một hồ sơ bệnh nhân** | Quản lý hồ sơ và tiểu sử, gửi lượt chẩn đoán, xem kết quả, lịch sử, ảnh, thử lại lượt lỗi, xoá lượt |
| **Quản trị viên** (`ADMIN`) | Người vận hành hệ thống; **1 tài khoản** seed từ `ADMIN_EMAIL` / `ADMIN_PASSWORD` | Quản lý tài khoản (xem, tạo bệnh nhân, khoá/mở khoá, xoá mềm), xem thống kê tổng hợp. **Không** đọc được lượt chẩn đoán, ảnh, tiểu sử (nhận 404) |

- Không có vai trò bác sĩ / kỹ thuật viên.
- Người chưa đăng nhập chỉ dùng được đăng ký, đăng nhập, quên mật khẩu.
- Mọi tài khoản tạo ra (tự đăng ký hoặc admin tạo) đều là `USER`. Không có API đổi vai trò.

## 2. Công nghệ phía backend và lưu trữ

| Thành phần | Công nghệ (phiên bản) | Vai trò / lý do chọn |
|---|---|---|
| Ngôn ngữ, nền tảng | **Java 21** (LTS), **Spring Boot 4.1.1**, Maven Wrapper | Hệ sinh thái lớn, cấu hình tự động, chạy được ngay không cần cài Maven |
| Web/REST | Spring Web MVC (`spring-boot-starter-webmvc`), Jackson 3 | REST JSON + multipart (gửi ảnh) |
| Bảo mật | **Spring Security 7** + OAuth2 Resource Server (JWT **HS256**), **BCrypt** | Xác thực stateless bằng JWT; phân quyền `@PreAuthorize`; mật khẩu băm BCrypt |
| Kiểm tra dữ liệu | Jakarta Bean Validation (`spring-boot-starter-validation`) | Ràng buộc trên DTO + annotation riêng `@StrongPassword`, `@VnPhone` |
| Truy cập dữ liệu | Spring Data JPA (Hibernate), `JdbcClient` (truy vấn thống kê) | Repository cho CRUD; SQL thuần cho thống kê tổng hợp (`percentile_cont`, `FILTER`) |
| CSDL | **PostgreSQL 17** | JSONB cho dữ liệu lâm sàng linh hoạt, partial unique index, `CHECK` mạnh |
| Quản lý schema | **Flyway** (V1–V10), Hibernate `ddl-auto: validate` | Schema chỉ đổi qua file migration có phiên bản |
| Email | `spring-boot-starter-mail` (JavaMail), `@Async` + `@TransactionalEventListener(AFTER_COMMIT)` | Gửi OTP HTML tiếng Việt, không chặn request; dev dùng **Mailpit** |
| Gọi service AI | Spring `RestClient` (HTTP nội bộ) | Gọi FastAPI `/predict/pg`, `/schema`, có timeout |
| Lưu ảnh | Hệ thống tệp (`APP_STORAGE_IMAGES_DIR`, mặc định `~/.silicocare/images`), `ImageIO` | Ảnh không nằm trong DB; tên tệp UUID; ảnh được mã hoá lại để xoá EXIF |
| Tài liệu API | **springdoc-openapi 3.1.1** | Swagger UI `/swagger-ui.html`, OpenAPI `/v3/api-docs` |
| Tiện ích | Lombok, Spring Boot DevTools | Giảm code lặp; tự khởi động lại khi dev |
| Kiểm thử | JUnit 5, Mockito, Spring Boot Test, **Testcontainers** (PostgreSQL), **GreenMail 2.1** | Test tích hợp với DB thật trong container và SMTP giả |
| Hạ tầng dev | **Docker Compose**: `postgres:17-alpine`, `axllent/mailpit` | Một lệnh dựng DB + hộp thư thử |

**Lưu trữ dữ liệu** gồm 3 nơi:

| Nơi | Chứa gì |
|---|---|
| PostgreSQL | Tài khoản, hồ sơ, tiểu sử (JSONB), refresh token (hash), OTP (hash), lượt chẩn đoán (đầu vào JSONB + kết quả) |
| Thư mục ảnh trên đĩa | Phim X-quang đã xoá EXIF, tên tệp = `image_storage_key` (UUID). DB chỉ lưu metadata + SHA-256 |
| Bộ nhớ trình duyệt (phía web) | Refresh token trong `localStorage`; access token chỉ trong bộ nhớ tab (xem tài liệu web) |

## 3. Tích hợp mô hình AI (phía backend)

Mô hình chạy trong **service FastAPI riêng** (`predict/`, Python, cổng 8001, chỉ nghe `127.0.0.1`, không xác thực). Web
**không bao giờ** gọi thẳng service này; mọi lời gọi đi qua backend (`prediction/PredictClient.java`).

| Endpoint của service AI | Backend dùng để |
|---|---|
| `GET /schema` | Lấy danh sách cột lâm sàng, kiểu (`so` số, `chu` chữ, `muc` danh mục) và các mức hợp lệ; `ClinicalValidator` dùng để kiểm `lamSang` **trước khi** gọi mô hình. Lấy một lần rồi giữ lại |
| `POST /predict/pg` (multipart: `lam_sang` JSON + `file` ảnh tuỳ chọn) | Chạy mô hình. Header `X-Model-Version`, `X-Model-Name` được lưu vào lượt |
| `GET /progress/{id}` | Bước đang chạy của lượt gửi kèm header `X-Request-Id` (received, check, ocr, features, scoring); backend chuyển tiếp cho web, xem dưới đây |
| `GET /health` | Kiểm tra mô hình đã nạp (dùng khi vận hành) |

**Hợp đồng dữ liệu** (backend kiểm tra chặt, sai → `502 PREDICT_BAD_RESPONSE`, không lưu gì):

- `xac_suat` ∈ [0, 1]; `nguong` theo nhóm; `bao_nguy_co` phải bằng `xac_suat ≥ nguong`; `co_anh` khớp việc có gửi ảnh.
- Lượt có phim có thêm `xac_suat_lam_sang` + `nguong_lam_sang` (cùng mô hình chạy không ảnh) và `xac_suat_anh` (chạy
  với ảnh, bỏ trống lâm sàng — **thử nghiệm**, không quyết định nhãn); có đủ cả 3 hoặc không có cái nào.
- `xac_suat_theo_fold` (độ dao động giữa các mô hình fold), `chu_y_vung` (mức chú ý 6 vùng phổi `RU RM RL LU LM LL`,
  chỉ tham khảo), `canh_bao` (câu cảnh báo tiếng Việt của mô hình).

**Xử lý lỗi và thời gian:**

| Tình huống | Backend làm gì |
|---|---|
| Mô hình trả kết quả | Lưu lượt `SUCCESS` (201) |
| Quá `PREDICT_TIMEOUT` (mặc định 45 s) | Lưu lượt `FAILED` + `PREDICT_TIMEOUT` (201), người dùng bấm **Thử lại** |
| Không kết nối được / 5xx | `503 PREDICT_UNAVAILABLE`, **không lưu** |
| Ảnh không phải phim X-quang phổi (service trả `400 NOT_CHEST_XRAY`) | `400 NOT_CHEST_XRAY`, không lưu; web quay về bước chọn ảnh |
| Service từ chối lâm sàng (422) / ảnh vì lý do khác (4xx) | `400 PREDICT_INVALID_INPUT` / `400 PREDICT_IMAGE_REJECTED`, không lưu |
| Tắt chức năng (`PREDICT_ENABLED=false`) | `503 PREDICT_DISABLED` |

Thời gian đo trên máy dev (CPU): chỉ lâm sàng ≈ 0,1–0,4 s; có ảnh ≈ 10–20 s (tách phổi PSPNet + dò chữ OCR chiếm phần
lớn). Service xử lý tuần tự từng ảnh. Thời gian thực tế của mỗi lượt được lưu ở `predictions.duration_ms` và tổng hợp
trong thống kê admin.

**Tiến độ thật:** web gửi `X-Request-Id` (UUID) cùng request chẩn đoán; backend chuyển header đó cho service AI, ghi nhớ
"mã này của người dùng nào" trong lúc request chạy và cho web hỏi `GET /api/predictions/progress/{id}`, backend lại hỏi
service AI `GET /progress/{id}`. Service AI ghi lại bước khi model bắt đầu từng bước (bọc hàm của model, không sửa gói
`ml/pg`) và ghi log thời gian từng bước (`PG stages (s): {...}`, không có dữ liệu bệnh nhân) để biết bước nào chậm.

**Nhận diện ảnh không phải phim X-quang phổi** (`predict/app/xray_check.py`) gồm hai bước, rẻ trước đắt sau. **Bước 1, màu**
(vài mili giây, chạy trước cả khi chờ lượt khác): phim X-quang là ảnh xám, ảnh có hơn 5% điểm ảnh mang màu rõ (chênh kênh
màu > 30) bị loại ngay (ngưỡng thấp vì áp phích nền trắng có vài khối màu chỉ khoảng 20%); 400 phim thật của bộ dữ liệu đều có
độ màu 0, còn phim chụp lại bằng điện thoại ám màu hay có chú thích màu chiếm > 5% ảnh cũng bị loại.
**Bước 2, có phổi không**, chỉ với ảnh xám: chạy ngay sau bước tách phổi PSPNet của mô
hình, dùng chung kết quả nên không tốn thêm thời gian. Chỉ chặn khi **không thấy rõ lá phổi nào** (lá phổi thấy rõ =
chiếm ≥ 2% ảnh và độ chắc trung bình ≥ 0,72), kể cả sau khi thử xoay ảnh 90°/270° (chỉ thử khi lượt đầu "thấy gì đó giống phổi" và chưa mất quá 15 giây, để ảnh sai bị loại sau
2 lần tách phổi thay vì 6); phổi nhỏ, lệch, một bên mờ hay mất
vẫn được chẩn đoán (đặc điểm của bệnh nhân), phim xoay ngang được nhận kèm cảnh báo. Ngưỡng đo ngày 01/12/2026 trên 400
phim thật của bộ dữ liệu đồ án + 400 biến thể (ám màu, âm bản, thu nhỏ, nén, cắt mép, có viền) và 87 ảnh không phải
X-quang: chặn 87/87, chặn nhầm 0/750 (số liệu của bước 2; bộ ảnh và công cụ đo không đưa vào repo).

Đặc tả cột lâm sàng: [bao-cao-truong-dau-vao-pg.md](bao-cao-truong-dau-vao-pg.md) và `predict/ml/pg/MO_TA_API.md`.

## 4. Tổng quan nghiệp vụ

```
Đăng ký (cấp mã BN-xxxxxx) ──► Đăng nhập (email hoặc SĐT) ──► Lần đầu: điền tiểu sử (giới tính, ngày sinh, nghề, hút thuốc…)
                                         │
                                         ▼
       Chẩn đoán mới: ngày khám + lâm sàng (+ tuỳ chọn phim) ── 1 request multipart ──► Backend
                                         │
       Backend: kiểm tra → làm sạch ảnh → chép giới tính/năm sinh từ hồ sơ → gọi mô hình PG → lưu 1 dòng predictions
                                         │      (quá 45 giây: lưu FAILED, có nút Thử lại)
                                         ▼
       Xem kết quả · Lịch sử · Xem lại phim · Thử lại lượt lỗi · Xoá lượt · (web) Xuất PDF

Quản trị viên: Tổng quan thống kê (tài khoản, số lượt, thời gian xử lý, tỉ lệ thành công) · Quản lý tài khoản
```

Các quy tắc nghiệp vụ cốt lõi:

1. **Một tài khoản bệnh nhân = một hồ sơ bệnh nhân.** Mã `BN-000001` cấp tự động từ sequence `user_code_seq`.
2. **Một lượt chẩn đoán = một lần khám, một kết quả, không sửa được.** Đổi thông tin thì gửi lượt mới. Mỗi lượt lưu nguyên
   `lamSang` lúc gửi, nên sửa hồ sơ về sau không làm đổi lượt cũ.
3. **Giới tính, năm sinh luôn lấy theo hồ sơ** (ghi đè giá trị client gửi, nếu hồ sơ đã có).
4. **Tiểu sử** là bản lưu sẵn để web điền form; backend không tự chép tiểu sử vào lượt.
5. **Chỉ chủ lượt** xem / xoá / thử lại được lượt của mình. Người khác, kể cả admin, nhận 404.
6. **Admin chỉ thấy số liệu tổng hợp** về tài khoản và hiệu năng (nguyên tắc tối thiểu quyền truy cập dữ liệu y tế).
7. Xoá tài khoản / lượt là **xoá mềm**; dữ liệu y tế được giữ lại nhưng ẩn khỏi API.

## 5. Yêu cầu chức năng

### 5.1. Tác nhân và ca sử dụng

```mermaid
flowchart LR
  K([Khách]) --- UC1[UC01 Đăng ký]
  K --- UC2[UC02 Đăng nhập]
  K --- UC3[UC03 Quên mật khẩu bằng OTP]
  BN([Bệnh nhân]) --- UC4[UC04 Làm mới phiên / Đăng xuất]
  BN --- UC5[UC05 Xem, sửa hồ sơ và tiểu sử]
  BN --- UC6[UC06 Đổi mật khẩu]
  BN --- UC7[UC07 Gửi lượt chẩn đoán]
  BN --- UC8[UC08 Xem danh sách / chi tiết lượt]
  BN --- UC9[UC09 Xem phim X-quang của lượt]
  BN --- UC10[UC10 Thử lại lượt lỗi]
  BN --- UC11[UC11 Xoá lượt]
  AD([Quản trị viên]) --- UC4
  AD --- UC5
  AD --- UC6
  AD --- UC12[UC12 Xem danh sách tài khoản]
  AD --- UC13[UC13 Tạo tài khoản bệnh nhân]
  AD --- UC14[UC14 Khoá / mở khoá tài khoản]
  AD --- UC15[UC15 Xoá mềm tài khoản]
  AD --- UC16[UC16 Xem thống kê hệ thống]
  UC7 -. gọi .-> AI[(Service AI)]
  UC3 -. gửi mail .-> MAIL[(SMTP)]
```

### 5.2. Đặc tả chức năng và API

Mọi endpoint (trừ `/api/auth/**`) cần header `Authorization: Bearer <accessToken>`.

| Mã | Chức năng | API | Quy tắc chính |
|---|---|---|---|
| UC01 | Đăng ký | `POST /api/auth/register` → 201 | Họ tên 2–150 ký tự; email hợp lệ, duy nhất (lưu chữ thường); SĐT di động VN tuỳ chọn, duy nhất, chuẩn hoá `0xxxxxxxxx`; mật khẩu 8–72 ký tự gồm chữ hoa, chữ thường, số, ký tự đặc biệt, không khoảng trắng. Luôn tạo `USER` + mã BN. API vẫn trả cặp token, nhưng web không dùng: thu hồi ngay refresh token, chuyển về trang đăng nhập kèm toast "Tạo tài khoản thành công" |
| UC02 | Đăng nhập | `POST /api/auth/login` → 200 | Bằng **email hoặc SĐT**. Sai → 401 cùng một thông báo (không lộ tài khoản tồn tại). Sai **5 lần liên tiếp → khoá 15 phút** (423). Bị admin khoá → 403. Thành công: xoá bộ đếm, ghi `last_login_at`; web mở trang **Tổng quan** cho cả bệnh nhân và admin |
| UC03 | Quên mật khẩu | `POST /forgot-password` (202) → `/verify-otp` (200, trả `resetToken`) → `/reset-password` (200) | OTP 6 số, hạn 5 phút, sai tối đa 5 lần, gửi lại sau 60 giây, mã mới vô hiệu mã cũ. Bước 1 **luôn trả cùng thông báo**. `resetToken` dùng 1 lần, hạn 15 phút. Đặt lại xong thu hồi mọi phiên; web chuyển ngay về trang đăng nhập kèm toast |
| UC04 | Làm mới phiên / Đăng xuất | `POST /api/auth/refresh`, `POST /api/auth/logout` (204) | Refresh **xoay vòng** (cấp cặp mới, thu hồi cái cũ). Dùng lại refresh token đã thu hồi → coi là bị lộ, thu hồi mọi phiên |
| UC05 | Hồ sơ | `GET` / `PUT /api/users/me` | `PUT` ghi đè toàn bộ; `tieuSu` không gửi thì giữ nguyên. Tiểu sử kiểm theo `TieuSu.java` (khoảng số, mã lựa chọn, chữ ≤ 500 ký tự) |
| UC06 | Đổi mật khẩu | `PUT /api/users/me/password` (204) | Cần mật khẩu cũ; mới khác cũ; thu hồi mọi phiên |
| UC07 | Gửi lượt chẩn đoán | `POST /api/predictions` (multipart `data` + `file`) → 201 | Có ảnh hoặc ≥ 1 giá trị lâm sàng. Ngày khám không ở tương lai, không trước ngày sinh. `lamSang` ≤ 200 cột, ≤ 32 KB, đúng cột/mức của mô hình. Ảnh PNG/JPEG theo nội dung, ≤ 10 MB, cạnh ngắn ≥ 256 px, mỗi cạnh ≤ 8000 px, xoá EXIF; ảnh không phải phim X-quang phổi → `400 NOT_CHEST_XRAY`, không lưu |
| UC08 | Xem lượt | `GET /api/predictions?page&size`, `GET /api/predictions/{id}` | Chỉ lượt của mình, mới nhất trước (theo ngày khám rồi thời điểm tạo), `size` 1–100 |
| UC09 | Xem phim | `GET /api/predictions/{id}/image` | Trả bytes ảnh, `Cache-Control: private, no-store` |
| UC10 | Thử lại | `POST /api/predictions/{id}/retry` → 200 | Chỉ lượt `FAILED` (khác → 409). Chạy lại với đúng dữ liệu đã lưu, ghi đè trên chính lượt |
| UC07b | Xem tiến độ lượt đang chạy | `GET /api/predictions/progress/{requestId}` → 200 `{stage}` | `requestId` do web tạo và gửi trong header `X-Request-Id` của UC07. Chỉ người gửi đọc được; mã lạ, của người khác hoặc đã xong → `stage` rỗng (không lộ mã nào đang chạy). Bước: `received`, `check`, `ocr`, `features`, `scoring`. Chỉ để hiển thị, không ảnh hưởng chẩn đoán |
| UC11 | Xoá lượt | `DELETE /api/predictions/{id}` → 204 | Xoá mềm; tệp ảnh giữ lại |
| UC12 | Danh sách tài khoản | `GET /api/users?role&q&page&size&sort&direction` | Chỉ ADMIN. Tìm trong email, họ tên, SĐT. Trả `AccountResponse` (**không** có ngày sinh, giới tính, tiểu sử) |
| UC13 | Tạo bệnh nhân | `POST /api/users` → 201 | Như đăng ký; luôn `USER` + mã BN |
| UC14 | Khoá / mở khoá | `PATCH /api/users/{id}/status` `{enabled}` | Không tự khoá mình. Khoá → thu hồi phiên. Mở khoá → xoá luôn khoá tạm do đăng nhập sai |
| UC15 | Xoá tài khoản | `DELETE /api/users/{id}` → 204 | Xoá mềm, không tự xoá mình, thu hồi phiên; email/SĐT được giải phóng để đăng ký lại |
| UC16 | Thống kê | `GET /api/admin/stats` | Chỉ ADMIN, cửa sổ 30 ngày, giờ Việt Nam: tổng/mới tài khoản và lượt; trung vị, p95 thời gian xử lý (chung, có ảnh, không ảnh); thành công/lỗi; 7 ngày gần nhất theo trạng thái; trung bình mỗi ngày theo 24 khung giờ (người dùng hoạt động khác nhau, số lượt) |

Định dạng response, ví dụ JSON và **toàn bộ mã lỗi**: [api-auth.md](api-auth.md), [api-predictions.md](api-predictions.md).

### 5.3. Định dạng lỗi thống nhất

Mọi lỗi (kể cả 401/403 sinh ở tầng filter của Spring Security) trả cùng một dạng, do `GlobalExceptionHandler` và
`DelegatingErrorHandlers` tạo:

```json
{ "timestamp": "…", "status": 400, "code": "VALIDATION_FAILED", "message": "Dữ liệu không hợp lệ.",
  "path": "/api/auth/register", "fieldErrors": { "email": "Email không hợp lệ." } }
```

`code` ổn định để client xử lý; `message` là tiếng Việt, hiển thị được ngay cho người dùng.

## 6. Yêu cầu phi chức năng

| Nhóm | Yêu cầu | Cách đáp ứng trong code |
|---|---|---|
| **Bảo mật xác thực** | Phiên an toàn, thu hồi được | JWT HS256 15 phút, khoá ký ≥ 32 byte (thiếu → không khởi động); refresh token 256 bit lưu **SHA-256**, xoay vòng, phát hiện dùng lại; stateless (`SessionCreationPolicy.STATELESS`) |
| | Mật khẩu | BCrypt; quy tắc mật khẩu mạnh `@StrongPassword`; khoá tạm 15 phút sau 5 lần sai |
| | Chống dò tài khoản | Đăng nhập sai và quên mật khẩu luôn trả cùng một thông báo |
| | OTP | 6 số, BCrypt, hạn 5 phút, tối đa 5 lần thử, giãn cách 60 giây, reset token dùng một lần |
| **Phân quyền** | Tối thiểu quyền | `@PreAuthorize("hasRole('ADMIN')")` cho API quản trị; dữ liệu y tế chỉ chủ sở hữu đọc được; không có quyền trả **404** (không lộ tồn tại) |
| **Riêng tư dữ liệu y tế** | Không rò rỉ qua log | Log không chứa mật khẩu, OTP, token, email, SĐT, họ tên, giá trị lâm sàng, điểm số; `toString()` của DTO nhạy cảm trả `[***]`; log lượt chẩn đoán chỉ có id, trạng thái, mã lỗi, thời gian |
| | Ảnh | Xoá EXIF (mã hoá lại), tên tệp ngẫu nhiên, không lưu tên gốc, `Cache-Control: private, no-store` |
| | Bí mật cấu hình | Đọc từ biến môi trường / `.env` (không commit) |
| | Admin không xem dữ liệu y tế | `AccountResponse` bỏ ngày sinh/giới tính/tiểu sử; thống kê chỉ đếm, không có điểm hay nhãn |
| **Toàn vẹn dữ liệu** | DB tự bảo vệ | `CHECK` ràng buộc trạng thái–kết quả (lượt `SUCCESS` phải có đủ điểm, nhãn khớp ngưỡng; `FAILED` chỉ có mã lỗi); unique partial index cho email/SĐT/mã BN; schema chỉ đổi qua Flyway |
| | Kiểm tra đầu vào | Bean Validation trên DTO; `ClinicalValidator` theo `/schema` của mô hình; kiểm tra phản hồi của mô hình |
| **Hiệu năng** | Không giữ kết nối DB khi chờ AI | Gọi mô hình **ngoài transaction**; chỉ ghi DB khi có kết quả |
| | Phản hồi kịp thời | Timeout kết nối 3 s, chờ mô hình 45 s; gửi mail bất đồng bộ sau commit; chỉ mục cho danh sách theo người dùng và thống kê theo thời gian |
| **Tin cậy** | Không mất lượt khi AI chậm | Hết giờ → lưu `FAILED`, thử lại trên chính lượt; lỗi khác không tạo dữ liệu rác |
| **Khả năng bảo trì** | Dễ đọc, dễ mở rộng | Chia gói theo tính năng (controller → service → repository); DTO tách entity; cấu hình tập trung `AppProperties`; tài liệu API sinh tự động (Swagger) |
| **Tương thích** | Dùng chung cho web và app mobile | REST JSON, CORS cho `localhost:3000` (web), `localhost:8081`, `localhost:19006`, `exp://*` (Expo) |
| **Khả năng kiểm thử** | Test lặp lại được | Bean `Clock` giả lập thời gian; Testcontainers (DB thật), GreenMail (SMTP giả), server AI giả trong test |

## 7. Biểu đồ lớp

Backend chia gói theo tính năng (`com.sillicosis.backend.*`): `auth`, `user`, `prediction`, `image`, `mail`, `stats`,
`config`, `common`. Mỗi tính năng theo mô hình **Controller → Service → Repository → Entity**, vào/ra bằng DTO.

### 7.1. Lớp thực thể (entity)

```mermaid
classDiagram
  class User {
    UUID id
    String email
    String phone
    String passwordHash
    String fullName
    Role role
    boolean enabled
    LocalDate birthDate
    Gender gender
    String code
    Map tieuSu
    int failedLoginAttempts
    Instant lockedUntil
    Instant lastLoginAt
    Instant deletedAt
    Instant createdAt
    Instant updatedAt
  }
  class RefreshToken {
    UUID id
    String tokenHash
    Instant expiresAt
    Instant revokedAt
    Instant createdAt
  }
  class PasswordResetOtp {
    UUID id
    String otpHash
    Instant expiresAt
    int attempts
    boolean used
    String resetTokenHash
    Instant resetTokenExpiresAt
    Instant createdAt
  }
  class Prediction {
    UUID id
    UUID userId
    LocalDate examDate
    Map lamSang
    String imageStorageKey
    String imageContentType
    Long imageSizeBytes
    Integer imageWidth
    Integer imageHeight
    String imageSha256
    PredictionStatus status
    String errorCode
    Double xacSuat
    Double nguong
    Boolean baoNguyCo
    Double xacSuatLamSang
    Double nguongLamSang
    Double xacSuatAnh
    List xacSuatTheoFold
    Boolean coAnh
    Map chuYVung
    List canhBao
    String modelName
    String modelVersion
    Integer durationMs
    UUID createdBy
    Instant deletedAt
    +applySuccess(result)
    +applyFailure(code)
    +hasImage() boolean
  }
  class Role { <<enum>> USER ADMIN }
  class Gender { <<enum>> MALE FEMALE OTHER }
  class PredictionStatus { <<enum>> SUCCESS FAILED }
  User "1" --> "0..*" RefreshToken
  User "1" --> "0..*" PasswordResetOtp
  User "1" --> "0..*" Prediction : userId
  User --> Role
  User --> Gender
  Prediction --> PredictionStatus
```

### 7.2. Lớp xử lý chính

```mermaid
classDiagram
  class AuthController
  class AuthService { +register() +login() +refresh() +logout() }
  class TokenService { +issueTokens() +revokeAll() }
  class PasswordResetService { +requestOtp() +verifyOtp() +resetPassword() }
  class MailService { +onOtpRequested() @Async }
  class UserController
  class AdminUserController
  class UserService { +getMe() +updateMe() +changePassword() +list() +get() +create() +updateStatus() +delete() }
  class UserAccounts { +normalizeEmail() +ensureUnique() +findByIdentifier() +assignPatientCode() }
  class AdminSeeder
  class PredictionController
  class PredictionService { +create() +retry() +listMine() +get() +image() +delete() }
  class ClinicalValidator { +validate(lamSang) }
  class PredictClient { +predict() +schema() }
  class ImageProcessor { +process(bytes) }
  class ImageStorage { +write() +read() +delete() }
  class AdminStatsController
  class AdminStatsService { +stats() }
  class GlobalExceptionHandler
  AuthController --> AuthService
  AuthController --> PasswordResetService
  AuthService --> TokenService
  AuthService --> UserAccounts
  PasswordResetService --> TokenService
  PasswordResetService ..> MailService : sự kiện OtpMailRequested
  UserController --> UserService
  AdminUserController --> UserService
  UserService --> TokenService
  UserService --> UserAccounts
  PredictionController --> PredictionService
  PredictionService --> ClinicalValidator
  PredictionService --> ImageProcessor
  PredictionService --> ImageStorage
  PredictionService --> PredictClient
  ClinicalValidator --> PredictClient : GET /schema
  AdminStatsController --> AdminStatsService
```

Các lớp hạ tầng: `SecurityConfig` (đường dẫn công khai, JWT encoder/decoder, CORS, BCrypt), `AppProperties` (mọi cấu
hình `app.*` có giá trị mặc định), `OpenApiConfig`, `ClockConfig`, `DelegatingErrorHandlers`; tiện ích `ApiException`,
`ApiError`, `PageResponse`, `PhoneNumbers`, `TokenHasher`, `@VnPhone`, `@StrongPassword`.

## 8. Biểu đồ tuần tự

### 8.1. Đăng nhập (có khoá tạm)

```mermaid
sequenceDiagram
  actor U as Người dùng
  participant C as AuthController
  participant S as AuthService
  participant DB as PostgreSQL
  participant T as TokenService
  U->>C: POST /api/auth/login {identifier, password}
  C->>S: login()
  S->>DB: tìm user theo email hoặc SĐT (chưa xoá)
  alt không có user / sai mật khẩu
    S->>DB: tăng failed_login_attempts (đủ 5 → locked_until = now + 15 phút)
    S-->>U: 401 INVALID_CREDENTIALS (hoặc 423 ACCOUNT_LOCKED)
  else đang bị khoá tạm / bị admin khoá
    S-->>U: 423 ACCOUNT_LOCKED / 403 ACCOUNT_DISABLED
  else đúng
    S->>DB: xoá bộ đếm, ghi last_login_at
    S->>T: issueTokens(user)
    T->>DB: lưu SHA-256 của refresh token
    T-->>S: access JWT 15 phút + refresh 7 ngày
    S-->>U: 200 AuthResponse
  end
```

### 8.2. Làm mới phiên (xoay vòng, phát hiện dùng lại)

```mermaid
sequenceDiagram
  actor W as Web/App
  participant A as AuthService
  participant T as TokenService
  participant DB as PostgreSQL
  W->>A: POST /api/auth/refresh {refreshToken}
  A->>DB: tìm theo SHA-256
  alt không có / hết hạn
    A-->>W: 401 INVALID_REFRESH_TOKEN
  else đã bị thu hồi (bị dùng lại)
    A->>T: revokeAll(userId)
    A-->>W: 401 INVALID_REFRESH_TOKEN
  else tài khoản bị khoá
    A-->>W: 403 ACCOUNT_DISABLED
  else hợp lệ
    A->>DB: thu hồi token cũ
    A->>T: issueTokens(user)
    T->>DB: lưu SHA-256 token mới
    A-->>W: 200 cặp token mới
  end
```

### 8.3. Quên mật khẩu bằng OTP

```mermaid
sequenceDiagram
  actor U as Người dùng
  participant P as PasswordResetService
  participant DB as PostgreSQL
  participant M as MailService (@Async)
  participant SMTP
  U->>P: POST /forgot-password {email}
  P->>DB: user tồn tại? lần gửi trước > 60 giây?
  opt có user và được gửi
    P->>DB: huỷ OTP cũ, lưu BCrypt(OTP), hạn 5 phút
    P-)M: sự kiện OtpMailRequested (sau commit)
    M-)SMTP: email HTML tiếng Việt chứa OTP
  end
  P-->>U: 202 (luôn cùng một thông báo)
  U->>P: POST /verify-otp {email, otp}
  P->>DB: so khớp, tăng attempts (đến 5 → huỷ mã)
  P-->>U: 200 {resetToken (1 lần, 15 phút)}
  U->>P: POST /reset-password {resetToken, newPassword}
  P->>DB: đổi password_hash, đánh dấu đã dùng, xoá khoá tạm
  P->>DB: thu hồi mọi refresh token
  P-->>U: 200
```

### 8.4. Gửi lượt chẩn đoán

```mermaid
sequenceDiagram
  actor U as Bệnh nhân (web)
  participant C as PredictionController
  participant S as PredictionService
  participant V as ClinicalValidator
  participant I as ImageProcessor
  participant AI as PredictClient → FastAPI
  participant FS as ImageStorage (đĩa)
  participant DB as PostgreSQL
  U->>C: POST /api/predictions (multipart data + file)
  C->>S: create(userId, data, file)
  S->>DB: user còn hoạt động?
  S->>V: kiểm lamSang (cột, kiểu, mức theo /schema)
  S->>I: kiểm định dạng/kích thước, xoá EXIF, SHA-256
  S->>S: chép giới tính/năm sinh từ hồ sơ vào lamSang
  S->>AI: POST /predict/pg (ngoài transaction, tối đa 45 s)
  Note over AI: tách phổi PSPNet → không thấy rõ lá phổi nào → 400 NOT_CHEST_XRAY
  alt có kết quả
    AI-->>S: xac_suat, nguong, bao_nguy_co, …
    S->>S: kiểm hợp đồng dữ liệu → status SUCCESS
  else quá thời gian
    S->>S: status FAILED, error_code PREDICT_TIMEOUT
  else không phải phim X-quang phổi / lỗi khác (không chạy, từ chối, trả sai)
    S-->>U: 4xx/5xx, không lưu gì
  end
  S->>FS: ghi ảnh (tên UUID)
  S->>DB: INSERT predictions (kèm duration_ms)
  S-->>U: 201 PredictionResponse
```

### 8.5. Thử lại lượt lỗi

```mermaid
sequenceDiagram
  actor U as Bệnh nhân
  participant S as PredictionService
  participant DB as PostgreSQL
  participant FS as ImageStorage
  participant AI as PredictClient
  U->>S: POST /api/predictions/{id}/retry
  S->>DB: lượt của chính user? status = FAILED? (khác → 404 / 409)
  opt lượt có ảnh
    S->>FS: đọc ảnh đã lưu (không đọc được → FAILED PREDICT_IMAGE_UNREADABLE)
  end
  S->>AI: chạy lại với đúng lamSang + ảnh đã lưu
  S->>DB: UPDATE kết quả trên chính dòng đó
  S-->>U: 200 PredictionResponse
```

### 8.6. Quản trị: khoá tài khoản và xem thống kê

```mermaid
sequenceDiagram
  actor A as Quản trị viên
  participant UC as AdminUserController
  participant US as UserService
  participant T as TokenService
  participant SC as AdminStatsController
  participant ST as AdminStatsService
  participant DB as PostgreSQL
  A->>UC: PATCH /api/users/{id}/status {enabled:false}
  Note over UC: @PreAuthorize ADMIN
  UC->>US: updateStatus()
  US->>US: không phải chính mình? (CANNOT_MODIFY_SELF)
  US->>DB: enabled = false
  US->>T: revokeAll(userId)
  US-->>A: 200 AccountResponse
  A->>SC: GET /api/admin/stats
  SC->>ST: stats()
  ST->>DB: COUNT, percentile_cont, FILTER theo giờ Việt Nam (30 ngày)
  ST-->>A: 200 AdminStatsResponse (chỉ số liệu tổng hợp)
```

## 9. Thiết kế cơ sở dữ liệu

### 9.1. Sơ đồ thực thể – quan hệ

```mermaid
erDiagram
  users ||--o{ refresh_tokens : "có"
  users ||--o{ password_reset_otp : "yêu cầu"
  users ||--o{ predictions : "sở hữu (user_id)"
  users ||--o{ predictions : "gửi (created_by)"
  users {
    UUID id PK
    VARCHAR email "unique khi chưa xoá"
    VARCHAR phone "unique khi chưa xoá"
    VARCHAR password_hash
    VARCHAR full_name
    VARCHAR role "USER | ADMIN"
    BOOLEAN enabled
    DATE birth_date
    VARCHAR gender "MALE | FEMALE | OTHER"
    VARCHAR code "BN-xxxxxx, unique"
    JSONB tieu_su
    INTEGER failed_login_attempts
    TIMESTAMPTZ locked_until
    TIMESTAMPTZ last_login_at
    TIMESTAMPTZ deleted_at
    TIMESTAMPTZ created_at
    TIMESTAMPTZ updated_at
  }
  refresh_tokens {
    UUID id PK
    UUID user_id FK
    VARCHAR token_hash "SHA-256, unique"
    TIMESTAMPTZ expires_at
    TIMESTAMPTZ revoked_at
    TIMESTAMPTZ created_at
  }
  password_reset_otp {
    UUID id PK
    UUID user_id FK
    VARCHAR otp_hash "BCrypt"
    TIMESTAMPTZ expires_at
    INTEGER attempts
    BOOLEAN used
    VARCHAR reset_token_hash "SHA-256, unique"
    TIMESTAMPTZ reset_token_expires_at
    TIMESTAMPTZ created_at
  }
  predictions {
    UUID id PK
    UUID user_id FK
    DATE exam_date
    JSONB lam_sang
    VARCHAR image_storage_key "unique"
    VARCHAR image_content_type
    BIGINT image_size_bytes
    INTEGER image_width
    INTEGER image_height
    VARCHAR image_sha256
    VARCHAR status "SUCCESS | FAILED"
    VARCHAR error_code
    DOUBLE xac_suat
    DOUBLE nguong
    BOOLEAN bao_nguy_co
    DOUBLE xac_suat_lam_sang
    DOUBLE nguong_lam_sang
    DOUBLE xac_suat_anh
    JSONB xac_suat_theo_fold
    BOOLEAN co_anh
    JSONB chu_y_vung
    JSONB canh_bao
    VARCHAR model_name
    VARCHAR model_version
    INTEGER duration_ms
    UUID created_by FK
    TIMESTAMPTZ deleted_at
    TIMESTAMPTZ created_at
    TIMESTAMPTZ updated_at
  }
```

Sequence `user_code_seq` cấp số cho mã bệnh nhân `BN-000001`.

### 9.2. Mô tả bảng

**`users`** — tài khoản kiêm hồ sơ bệnh nhân.

| Cột | Kiểu | Ràng buộc / ý nghĩa |
|---|---|---|
| `id` | UUID | Khoá chính |
| `email` | VARCHAR(255) | Bắt buộc, chữ thường; **unique trong các dòng chưa xoá** (`ux_users_email_active`) |
| `phone` | VARCHAR(20) | Tuỳ chọn, dạng `0xxxxxxxxx`; unique khi chưa xoá và khác null |
| `password_hash` | VARCHAR(100) | BCrypt |
| `full_name` | VARCHAR(150) | Bắt buộc |
| `role` | VARCHAR(20) | `CHECK IN ('USER','ADMIN')`, có chỉ mục |
| `enabled` | BOOLEAN | Mặc định TRUE; FALSE = admin khoá |
| `birth_date`, `gender` | DATE, VARCHAR(10) | Hồ sơ; `gender CHECK IN ('MALE','FEMALE','OTHER')` |
| `code` | VARCHAR(20) | Mã bệnh nhân, null với ADMIN, unique |
| `tieu_su` | JSONB | Mặc định `{}`; các cột nghề nghiệp, phơi nhiễm, hút thuốc, tiền sử (xem [api-auth.md](api-auth.md) mục 3) |
| `failed_login_attempts`, `locked_until` | INTEGER, TIMESTAMPTZ | Khoá tạm khi sai mật khẩu |
| `last_login_at` | TIMESTAMPTZ | Lần đăng nhập gần nhất (V10) |
| `deleted_at`, `created_at`, `updated_at` | TIMESTAMPTZ | Xoá mềm, dấu thời gian |

**`refresh_tokens`** — refresh token đang phát hành: `user_id` → `users(id)` `ON DELETE CASCADE`; `token_hash`
VARCHAR(64) unique; `expires_at`, `revoked_at`, `created_at` (dùng để thống kê hoạt động theo giờ). Chỉ mục:
`(user_id)`, `(created_at)`.

**`password_reset_otp`** — mỗi lần yêu cầu quên mật khẩu: `otp_hash`, `expires_at`, `attempts`, `used`,
`reset_token_hash` (unique khi khác null), `reset_token_expires_at`. Chỉ mục `(user_id, created_at DESC)`.

**`predictions`** — lượt chẩn đoán: đầu vào, ảnh và kết quả trên một dòng.

| Nhóm cột | Cột | Ràng buộc / ý nghĩa |
|---|---|---|
| Khoá | `id`, `user_id` → `users`, `created_by` → `users` | Chủ lượt và người gửi |
| Đầu vào | `exam_date` DATE, `lam_sang` JSONB | Đã kèm giới tính/năm sinh lấy từ hồ sơ |
| Ảnh | `image_storage_key`, `image_content_type` (`image/png`\|`image/jpeg`), `image_size_bytes`, `image_width`, `image_height`, `image_sha256` | **Có đủ cả hoặc null cả** (`predictions_image_check`); `image_storage_key` unique |
| Kết quả | `status` (`SUCCESS`\|`FAILED`), `error_code`, `xac_suat`, `nguong`, `bao_nguy_co`, `xac_suat_theo_fold` (mảng), `co_anh`, `chu_y_vung` (object), `canh_bao` (mảng), `model_name`, `model_version` | `predictions_result_check`: `SUCCESS` có đủ điểm, `bao_nguy_co = (xac_suat >= nguong)`, `co_anh` = có ảnh, không ảnh thì không có `chu_y_vung`; `FAILED` chỉ có `error_code` |
| Điểm thành phần | `xac_suat_lam_sang`, `nguong_lam_sang`, `xac_suat_anh` | Chỉ lượt `SUCCESS` có ảnh, có đủ cả 3 hoặc không có (`predictions_diem_thanh_phan_check`) |
| Vận hành | `duration_ms` (≥ 0) | Thời gian chạy mô hình (V10) |
| Thời gian | `deleted_at`, `created_at`, `updated_at` | |

Chỉ mục: `(user_id, exam_date DESC, created_at DESC)` và `(exam_date DESC, created_at DESC)` cho danh sách;
`(created_at)` cho thống kê — đều là partial index `WHERE deleted_at IS NULL`.

### 9.3. Quy ước thiết kế

- Khoá chính UUID; thời gian `TIMESTAMPTZ` lưu UTC (`hibernate.jdbc.time_zone: UTC`); thống kê đổi sang giờ Việt Nam
  bằng `AT TIME ZONE 'Asia/Ho_Chi_Minh'`.
- Xoá mềm bằng `deleted_at`; unique dùng **partial index** để email/SĐT của tài khoản đã xoá được dùng lại.
- Không lưu bí mật dạng gốc: mật khẩu, OTP → BCrypt; refresh token, reset token → SHA-256.
- Dữ liệu lâm sàng lưu **JSONB** vì danh sách cột (~115 trường) đi theo mô hình và có thể đổi mà không cần migration.
- Ảnh lưu trên đĩa; DB giữ metadata và SHA-256 (tính sau khi xoá EXIF).

### 9.4. Lịch sử migration (Flyway, `src/main/resources/db/migration`)

| File | Nội dung |
|---|---|
| `V1__init_auth.sql` | `users`, `refresh_tokens`, `password_reset_otp`; bảng giai đoạn đầu `images`, `patients`, `visits` |
| `V2`, `V3` | `predictions` của các mô hình thử nghiệm đầu tiên (nay đã bỏ) |
| `V4__predictions_merge_visits_images.sql` | Gộp `visits` + `images` + `predictions` thành bảng `predictions` một dòng mỗi lượt |
| `V5__merge_patients_into_users.sql` | Gộp `patients` vào `users` (giữ mã BN), sequence thành `user_code_seq` |
| `V6__users_tieu_su.sql` | Thêm `users.tieu_su` (JSONB), bỏ các cột hồ sơ cũ |
| `V7__predictions_pg.sql` | Chuyển sang mô hình PG: xoá lượt cũ (dữ liệu thử), bỏ cột của mô hình trước, thêm `xac_suat`, `xac_suat_theo_fold`, `chu_y_vung`, `canh_bao` |
| `V8__predictions_pg_nguong.sql` | PG-noctx: bỏ tỉnh khỏi tiểu sử, thêm `nguong`, `bao_nguy_co` + ràng buộc nhãn khớp ngưỡng (xoá lượt PG chưa có ngưỡng) |
| `V9__predictions_diem_thanh_phan.sql` | Thêm `xac_suat_lam_sang`, `nguong_lam_sang`, `xac_suat_anh` cho lượt có phim |
| `V10__admin_stats.sql` | `users.last_login_at`, `predictions.duration_ms`, chỉ mục thống kê theo thời gian |

## 10. Kiến trúc và môi trường triển khai

### 10.1. Kiến trúc tổng thể

```
 ┌──────────────────────┐      ┌───────────────────────┐
 │  Web Next.js :3000   │      │ App React Native      │
 │  (sillicosis-web)    │      │ (dự kiến, dùng chung) │
 └──────────┬───────────┘      └───────────┬───────────┘
            │  HTTPS/JSON, multipart · Authorization: Bearer <JWT>
            ▼                              ▼
 ┌─────────────────────────────────────────────────────────┐
 │      Backend Spring Boot :8080 (silicosis-backend)      │
 │  Security filter (JWT) → Controller → Service → Repo    │
 └───┬──────────────┬────────────────┬───────────────┬─────┘
     │ JDBC         │ SMTP           │ HTTP nội bộ    │ tệp
     ▼              ▼                ▼                ▼
 ┌──────────┐ ┌─────────────┐ ┌────────────────────┐ ┌──────────────┐
 │PostgreSQL│ │Mailpit/Gmail│ │ FastAPI :8001      │ │ Thư mục ảnh  │
 │  :5432   │ │ :1025/:587  │ │ mô hình PG (Python)│ │ (UUID.png)   │
 └──────────┘ └─────────────┘ └────────────────────┘ └──────────────┘
```

- Kiến trúc **client–server nhiều tầng**; backend là điểm vào duy nhất, chịu trách nhiệm xác thực, phân quyền, kiểm tra
  dữ liệu và lưu trữ. Service AI tách riêng, không trạng thái, không lưu ảnh hay dữ liệu lâm sàng.
- Backend **stateless** (JWT), có thể chạy nhiều bản sau load balancer nếu thư mục ảnh dùng chung.

### 10.2. Cấu trúc thư mục

```
silicosis-backend/
├── pom.xml, mvnw(.cmd)              Maven + wrapper
├── docker-compose.yml               Postgres 17 + Mailpit cho dev
├── .env.example                     Mẫu biến môi trường → copy thành .env (KHÔNG commit .env)
├── docs/                            overview_BE.md (file này), api-auth.md, api-predictions.md, bao-cao-truong-dau-vao-pg.md
├── src/main/java/com/sillicosis/backend/
│   ├── BackendApplication.java      Điểm khởi động, @EnableAsync
│   ├── config/                      SecurityConfig, AppProperties, OpenApiConfig, ClockConfig, DelegatingErrorHandlers
│   ├── common/                      GlobalExceptionHandler, ApiError/ApiException, PageResponse, PhoneNumbers, VnPhone,
│   │                                StrongPassword, TokenHasher, MessageResponse, InvalidFieldsException
│   ├── auth/                        /api/auth/**: AuthService, TokenService, PasswordResetService, RefreshToken, PasswordResetOtp
│   ├── mail/                        MailService (@Async, sau commit), OtpMailRequested
│   ├── user/                        /api/users/me, /api/users: UserService, UserAccounts, AdminSeeder, TieuSu, User, Role, Gender
│   ├── prediction/                  /api/predictions: PredictionService, PredictClient, ClinicalValidator, Prediction, …
│   ├── image/                       ImageProcessor (kiểm tra, xoá EXIF, SHA-256), ImageStorage (đọc/ghi đĩa)
│   └── stats/                       /api/admin/stats: AdminStatsService (SQL tổng hợp), AdminStatsResponse
├── src/main/resources/
│   ├── application.yaml             Cấu hình; giá trị nhạy cảm đọc từ biến môi trường / .env
│   └── db/migration/                Flyway V1…V10 (chỉ THÊM file mới)
├── src/test/java/…                  Unit + integration test (mục 11)
└── predict/                         Service AI (Python/FastAPI) — tài liệu riêng (predict/README.md)
    └── app/                         main.py (API), pg.py (gọi mô hình), xray_check.py (nhận diện ảnh), progress.py (tiến độ)
```

### 10.3. Biến môi trường chính

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | `jdbc:postgresql://localhost:5432/silicocare`, `silicocare`, — | Kết nối PostgreSQL |
| `JWT_SECRET` | — (bắt buộc, ≥ 32 byte) | Khoá ký JWT |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | — | Seed tài khoản admin khi khởi động |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_STARTTLS`, `MAIL_FROM` | Mailpit `localhost:1025` | SMTP (Gmail: `smtp.gmail.com:587` + App Password) |
| `APP_STORAGE_IMAGES_DIR` | `~/.silicocare/images` | Thư mục ảnh |
| `APP_IMAGE_MAX_UPLOAD_SIZE`, `APP_IMAGE_MIN_SHORT_SIDE`, `APP_IMAGE_MAX_DIMENSION` | 10MB, 256, 8000 | Giới hạn ảnh |
| `APP_PREDICTION_LAM_SANG_MAX_SIZE` | 32KB | Giới hạn `lamSang` |
| `PREDICT_ENABLED`, `PREDICT_BASE_URL`, `PREDICT_TIMEOUT`, `PREDICT_CONNECT_TIMEOUT` | true, `http://localhost:8001`, 45s, 3s | Service AI |
| `SERVER_PORT` | 8080 | Cổng backend |

TTL token, số lần sai, thời gian khoá, OTP… có giá trị mặc định trong `AppProperties` (`app.jwt.*`, `app.security.*`,
`app.otp.*`); CORS ở `app.cors.allowed-origin-patterns`.

### 10.4. Cài đặt và chạy (môi trường dev)

Yêu cầu: **JDK 21**, **Docker Desktop** (DB dev và test), Git. Không cần cài Maven. Service AI cần Python (xem
[predict/README.md](../predict/README.md)).

```powershell
cd silicosis-backend
copy .env.example .env                    # sửa DB_PASSWORD, JWT_SECRET, ADMIN_*, MAIL_* (Mailpit: localhost:1025, auth/starttls=false)
docker compose --env-file .env up -d      # Postgres :5432, Mailpit (SMTP :1025, web :8025)
.\mvnw.cmd spring-boot:run                # macOS/Linux: ./mvnw spring-boot:run
```

- Flyway tự tạo/nâng schema; `AdminSeeder` tạo admin. Swagger: <http://localhost:8080/swagger-ui.html> (bấm
  **Authorize**, dán `accessToken`). Hộp thư OTP: <http://localhost:8025>.
- Service AI (tuỳ chọn): `cd predict` → tạo venv, cài `requirements.txt`, chạy `python scripts/download_biovil.py`
  (tải BioViL-T ~105 MB; trọng số PG đã có sẵn trong repo), rồi chạy `python -m uvicorn app.main:app --host 127.0.0.1 --port 8001`; kiểm tra <http://127.0.0.1:8001/health>. Không chạy
  service AI thì gửi chẩn đoán trả `503 PREDICT_UNAVAILABLE`.
- ⚠️ `spring-boot:run` có **devtools**: mỗi lần biên dịch lại (kể cả khi chạy `mvnw test`) backend tự khởi động lại và
  **chạy migration mới lên DB dev**. Sao lưu DB trước khi kéo code có migration mới.

**Lỗi thường gặp:**

| Hiện tượng | Cách xử lý |
|---|---|
| `JWT_SECRET phải được đặt và dài tối thiểu 32 byte` | Đặt `JWT_SECRET` trong `.env` |
| `Hãy đặt DB_PASSWORD trong .env` khi `docker compose up` | Thiếu `DB_PASSWORD` hoặc quên `--env-file .env` |
| Lỗi Flyway / `validate` schema | Entity và migration lệch, hoặc DB đã chạy migration nhánh khác. Dev: `docker compose down -v` (**mất dữ liệu local**) |
| Không nhận mail OTP | `MAIL_*` chưa trỏ Mailpit, hoặc chưa đủ 60 giây từ lần gửi trước |
| Web báo lỗi CORS | Thêm origin vào `app.cors.allowed-origin-patterns` |
| Gửi chẩn đoán báo `PREDICT_UNAVAILABLE` | Service AI chưa chạy ở `PREDICT_BASE_URL` hoặc chưa nạp mô hình (`/health`) |
| 415 khi gửi chẩn đoán | Không phải multipart, hoặc phần `data` thiếu `type: application/json` |

### 10.5. Triển khai bằng Docker (đã chạy thử ngày 08/12/2026)

Toàn bộ hệ thống chạy bằng `deploy/docker-compose.yml`; hướng dẫn từng bước ở [README](../README.md) mục 6.

```
Người dùng ──► nginx :80 ──┬─ /api/**, Swagger ──► backend :8080 ──┬─► postgres :5432   (volume pgdata)
                           │                                       ├─► predict :8001    (trọng số trong image)
                           └─ còn lại ──► web :3000 (Next.js)      └─► ảnh X-quang      (volume images)
```

| Container | Image | Dung lượng | RAM khi rảnh |
|---|---|---|---|
| `predict` | `silicocare-predict` (python:3.13-slim, torch CPU, trọng số PG + BioViL-T + PSPNet đóng sẵn) | 3,9 GB | ~0,8 GB |
| `backend` | `silicocare-backend` (Temurin 21 JRE, build nhiều giai đoạn) | 605 MB | ~430 MB |
| `web` | `silicocare-web` (node:22-alpine, Next.js standalone) | 340 MB | ~40 MB |
| `postgres`, `nginx` | `postgres:17-alpine`, `nginx:1.27-alpine` | — | ~60 MB |

- Chỉ **nginx** mở cổng ra ngoài. Web và API cùng địa chỉ (`NEXT_PUBLIC_API_URL=/`) nên không cần cấu hình CORS; backend đọc
  `X-Forwarded-*` (`SERVER_FORWARD_HEADERS_STRATEGY=framework`) nên chạy đúng cả sau tunnel / reverse proxy HTTPS.
- Cấu hình và bí mật ở `deploy/.env` (không commit). Trọng số PG (~28 MB) có sẵn trong repo và được chép vào image `predict`; file BioViL-T (~105 MB) và PSPNet được tải lúc build, nên lần build đầu cần Internet và sau đó container chạy không cần mạng.
- HTTPS: đặt phía trước một reverse proxy có TLS hoặc dùng Cloudflare Tunnel. Sao lưu định kỳ hai volume `pgdata`, `images`.

## 11. Thử nghiệm và đánh giá

### 11.1. Bộ kiểm thử tự động

Chạy: `.\mvnw.cmd test` (Docker phải đang chạy; Testcontainers dựng PostgreSQL riêng, không đụng DB dev).

| Lớp test | Loại | Nội dung kiểm tra |
|---|---|---|
| `AuthFlowIntegrationTest` | Tích hợp (Testcontainers + GreenMail) | Luồng đầy đủ register → login → forgot → verify OTP (mail thật qua GreenMail) → reset; đăng nhập bằng SĐT và khoá sau 5 lần sai; định dạng lỗi thống nhất; Swagger công khai; API quản trị chỉ cho ADMIN; admin quản lý tài khoản; người dùng sửa hồ sơ và đổi mật khẩu |
| `PredictionApiIntegrationTest` | Tích hợp (server AI giả) | Ảnh + lâm sàng trong một request và chép hồ sơ vào `lamSang`; chỉ lâm sàng; chỉ ảnh; từ chối `tinh`; nhãn mô hình không khớp ngưỡng → 502 và không lưu; nhận nhãn codebook; lâm sàng sai bị chặn trước khi gọi mô hình; ảnh không phải X-quang (`NOT_CHEST_XRAY`) không lưu lượt; tiến độ đọc được bởi chủ lượt đang chạy, người khác không đọc được; chỉ hết giờ mới lưu `FAILED` và thử lại cập nhật đúng dòng; **admin** không đọc được lượt (404) nhưng xem được thống kê |
| `AuthServiceTest` | Unit | Đăng ký, trùng email/SĐT, khoá tạm, refresh xoay vòng và phát hiện dùng lại token đã thu hồi, đăng xuất |
| `PasswordResetServiceTest` | Unit | OTP: hạn, số lần thử, giãn cách gửi lại, không lộ tài khoản, reset token một lần |
| `PredictionServiceTest` | Unit | Kiểm tra đầu vào, chép hồ sơ vào `lamSang`, xử lý từng loại lỗi của mô hình (gồm `NOT_CHEST_XRAY` → 400), tiến độ không hỏi service AI với mã lạ |
| `ClinicalValidatorTest` | Unit | Cột lạ, cột tự tính, mã danh mục, số có dấu phẩy, chữ tự do |
| `ImageProcessorTest` | Unit | Định dạng theo nội dung, kích thước, xoá EXIF |
| `UserServiceTest` | Unit | Tạo tài khoản, khoá/mở khoá, không tự sửa chính mình, `AccountResponse` |
| `PhoneNumbersTest`, `StrongPasswordTest` | Unit (tham số hoá) | Quy tắc SĐT Việt Nam, mật khẩu mạnh |
| `BackendApplicationTests` | Khói | Ngữ cảnh Spring khởi động với Flyway V1–V10 |

**Kết quả chạy lại ngày 13/12/2026 (cần Docker cho Testcontainers): 96 test backend, 0 lỗi, 0 bỏ qua** (`./mvnw test`).
Chạy lại trước khi trích số liệu vào báo cáo.

Service AI (`cd predict; .venv\Scripts\python -m pytest -q`):
- `tests/test_xray_check.py` kiểm luật nhận diện bằng PSPNet giả (bước màu: ảnh xám/ám nhẹ/ít điểm màu/áp phích nền
  trắng; bước phổi: hai phổi rõ, một phổi đủ, ca khó nhất của bộ đo, âm bản, phim xoay, cổng xoay, ngân sách thời gian,
  ảnh dẹt, nhớ kết quả tách phổi), `tests/test_progress.py` kiểm tiến độ (mã yêu cầu, bước chỉ đi tới, thứ tự bước khi
  mô hình chạy), `tests/test_preprocess.py`: **39 bài đạt**, chạy nhanh (~35 giây), không cần trọng số.
- `tests/test_pg.py` chạy mô hình PG thật bằng trọng số có sẵn trong repo; các bài có ảnh cần thêm file BioViL-T (chạy
  `scripts/download_biovil.py` trước, thiếu thì tự bỏ qua) và RAM đủ: **39 bài đạt** (~85 giây trên CPU).

### 11.2. Kiểm thử thủ công gợi ý (dữ liệu giả)

1. Đăng ký → đăng nhập → điền tiểu sử → gửi lượt chỉ lâm sàng → xem kết quả, lịch sử.
2. Gửi lượt có phim → kiểm tra `xacSuatLamSang`, `xacSuatAnh`, `chuYVung`; tắt service AI rồi gửi → `503`.
3. Quên mật khẩu: lấy OTP ở Mailpit; nhập sai 5 lần → `OTP_ATTEMPTS_EXCEEDED`; gửi lại trước 60 giây → không có mail mới.
4. Đăng nhập sai 5 lần → `423`; admin mở khoá → đăng nhập được ngay.
5. Admin gọi `GET /api/predictions/{id}` của bệnh nhân → `404`; `GET /api/admin/stats` → chỉ số liệu tổng hợp.

### 11.3. Số liệu đánh giá có sẵn

- **Thời gian xử lý** mỗi lượt (`duration_ms`): trung vị, p95, theo có/không ảnh — đọc từ `GET /api/admin/stats` hoặc
  SQL trên bảng `predictions` (chỉ số tổng hợp).
- **Tỉ lệ thành công** (`SUCCESS` / tổng) và phân bố hoạt động theo giờ, theo ngày.
- Đánh giá độ chính xác của **mô hình** (AUC, độ nhạy, độ đặc hiệu, ngưỡng Youden) thuộc repo nghiên cứu mô hình [DO-AN-TOT-NGHIEP-E22-T02](https://github.com/Do-Trung-Quan/DO-AN-TOT-NGHIEP-E22-T02).

> Chỉ dùng **dữ liệu giả** khi chụp màn hình hay đưa số liệu vào báo cáo; không đưa dữ liệu bệnh nhân thật.

### 11.4. Kiểm tra đầu-cuối trên bản Docker (08/12/2026)

Chạy trên laptop Core i5-1135G7 (4 nhân), không GPU; dữ liệu giả và một phim X-quang ngực công khai (Wikimedia Commons,
public domain). **20/20 kiểm tra API đạt**: cùng nguồn / sau tunnel HTTPS / nguồn lạ bị chặn; đăng ký, đăng nhập bằng SĐT,
refresh, cập nhật hồ sơ; chẩn đoán chỉ lâm sàng và có phim; từ chối ảnh màu và ảnh xám không phải X-quang; tiến độ thật;
xem ảnh; lịch sử; gửi OTP qua Gmail; thống kê admin; admin không đọc được lượt của bệnh nhân. Luồng giao diện (đăng nhập,
chẩn đoán 3 bước, kết quả, xuất PDF, lịch sử, trang admin) chạy không lỗi.

| Thao tác | Thời gian đo được |
|---|---|
| Chẩn đoán chỉ lâm sàng | 0,6 s |
| Từ chối ảnh màu | 0,3 s |
| Từ chối ảnh xám không phải X-quang (2 lần tách phổi) | ~22 s |
| Chẩn đoán có phim X-quang | 27–38 s (nhận diện ảnh ~19 s, đặc trưng ảnh ~14 s, còn lại ~2 s) |

## 12. Hạn chế và hướng phát triển

**Hạn chế hiện tại:**

| Hạn chế | Ghi chú |
|---|---|
| Nhận diện ảnh chỉ phân biệt "có phổi / không có phổi" | Ảnh không phải X-quang phổi bị chặn (`NOT_CHEST_XRAY`), nhưng chưa phân biệt phim nghiêng, phim chụp màn hình có phổi hay phim chất lượng kém; web đã bỏ ô tick xác nhận. Bộ đo chưa có X-quang bộ phận khác, CT, MRI |
| Không có vai trò bác sĩ, ghi chú chuyên môn | Ngoài phạm vi giai đoạn này |
| Email bắt buộc | Quên mật khẩu chỉ qua email; bệnh nhân không có email phải nhờ admin |
| Service AI xử lý tuần tự | Hai người gửi ảnh cùng lúc thì người sau chờ; lượt quá 45 giây thành `FAILED` |
| Access token còn hiệu lực tới 15 phút sau khi khoá / đổi mật khẩu | Do JWT stateless; refresh token thì bị thu hồi ngay |
| Ảnh lưu trên đĩa cục bộ | Nhiều bản backend cần thư mục dùng chung hoặc kho đối tượng |
| Tiến độ chẩn đoán chỉ có tên bước | Service AI báo bước đang chạy (nhận diện ảnh, dò chữ, đặc trưng ảnh, tính điểm) nhưng không báo % bên trong bước; tiến độ lưu trong bộ nhớ nên chỉ đúng khi chạy một bản backend và một bản service AI |
| Lượt tạo trước V9/V10 | Không có điểm thành phần / `duration_ms` |

**Hướng phát triển:**

- Mở rộng nhận diện ảnh: đo thêm trên X-quang bộ phận khác, CT, MRI; phân biệt phim nghiêng, kiểm tra chất lượng phim.
- Chẩn đoán bất đồng bộ (hàng đợi + SSE/WebSocket báo tiến độ thật), chạy nhiều worker mô hình.
- Vai trò bác sĩ: xem lượt được chia sẻ, ghi chú chuyên môn, nhật ký truy cập (audit log) dữ liệu y tế.
- App React Native dùng chung API; thông báo đẩy khi có kết quả.
- Lưu ảnh trên kho đối tượng (S3/MinIO) có mã hoá; sao lưu tự động.
- Đăng nhập không cần email (OTP qua SMS), xác thực hai lớp cho admin.
- Danh sách thu hồi access token (hoặc rút TTL) để khoá có hiệu lực ngay.
- CI chạy test tự động; đẩy image lên registry và triển khai lên máy chủ có HTTPS (hiện mới chạy bằng Docker Compose cục bộ).

## 13. Quy ước khi đóng góp

- **Git:** làm trên branch riêng rồi gộp vào `main`, commit nhỏ, chạy `./mvnw test` trước khi đẩy. Trọng số lớn (> 100 MB) không đưa vào git, dùng script tải như `predict/scripts/download_biovil.py`.
- **DB:** đổi schema bằng file mới `V<n+1>__mo_ta.sql`; **không sửa** migration đã chạy.
- **API:** controller chỉ nhận/trả DTO; lỗi nghiệp vụ ném `ApiException` với `code` rõ ràng; không có quyền trả 404;
  thêm/đổi API thì cập nhật `docs/api-*.md`.
- **Dữ liệu y tế:** không log mật khẩu, OTP, token, SĐT, họ tên, giá trị lâm sàng, điểm; không commit `.env`, mật khẩu
  SMTP; không đưa dữ liệu bệnh nhân thật vào seed/test.
- **Trường lâm sàng** đổi thì phải khớp: `predict/ml/pg/MO_TA_API.md`, `/schema` của service AI (ClinicalValidator đọc
  từ đây), `src/constants/clinicalFields.ts` bên web.
- Dùng chữ **"chẩn đoán"**, không dùng "dự đoán", trong text hiển thị và tài liệu.

## 14. Tài liệu tham khảo

1. Spring Boot Reference Documentation — <https://docs.spring.io/spring-boot/>
2. Spring Security Reference (OAuth2 Resource Server, JWT) — <https://docs.spring.io/spring-security/reference/>
3. Spring Data JPA — <https://docs.spring.io/spring-data/jpa/reference/>
4. PostgreSQL 17 Documentation (JSONB, partial index, `percentile_cont`) — <https://www.postgresql.org/docs/17/>
5. Flyway Documentation — <https://documentation.red-gate.com/flyway>
6. springdoc-openapi — <https://springdoc.org/>
7. Testcontainers for Java — <https://java.testcontainers.org/>
8. GreenMail — <https://greenmail-mail-test.github.io/greenmail/>
9. RFC 7519 — JSON Web Token (JWT) — <https://datatracker.ietf.org/doc/html/rfc7519>
10. OWASP Cheat Sheet Series: Password Storage, Authentication, Forgot Password — <https://cheatsheetseries.owasp.org/>
11. Mailpit — <https://mailpit.axllent.org/>
12. FastAPI (service AI) — <https://fastapi.tiangolo.com/>
