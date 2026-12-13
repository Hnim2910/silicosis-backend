# 🫁 SilicoCare — Backend & AI Service

<p align="center">
  <img src="https://img.shields.io/badge/version-1.0.0-blue.svg" alt="Version" />
  <img src="https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/PostgreSQL-17-336791?logo=postgresql&logoColor=white" alt="PostgreSQL" />
  <img src="https://img.shields.io/badge/Flyway-migrations-CC0200?logo=flyway&logoColor=white" alt="Flyway" />
  <img src="https://img.shields.io/badge/FastAPI-0.121-009688?logo=fastapi&logoColor=white" alt="FastAPI" />
  <img src="https://img.shields.io/badge/PyTorch-2.6-EE4C2C?logo=pytorch&logoColor=white" alt="PyTorch" />
  <img src="https://img.shields.io/badge/Docker-ready-2496ED?logo=docker&logoColor=white" alt="Docker" />
</p>

> Hệ thống hỗ trợ sàng lọc **bệnh bụi phổi silic** (đồ án tốt nghiệp) — **Phần Backend**: REST API Spring Boot quản lý tài
> khoản, hồ sơ bệnh nhân và lượt chẩn đoán; tích hợp **mô hình AI PG** (Graph Transformer kết hợp phim X-quang ngực và
> thông tin lâm sàng) chạy trong một service FastAPI riêng, tự nhận diện ảnh không phải phim X-quang phổi và báo tiến độ
> chẩn đoán theo thời gian thực.

> ⚠️ **Công cụ sàng lọc thử nghiệm, không thay thế chẩn đoán của bác sĩ.**

---

## 📖 1. Giới thiệu dự án (Overview)

Bệnh bụi phổi silic là bệnh nghề nghiệp do hít phải bụi silic (khai thác, nghiền, mài đá, xây dựng…). Bệnh tiến triển
âm thầm, khó phát hiện sớm nếu không khám định kỳ và đọc phim X-quang chuyên khoa.

**SilicoCare** hỗ trợ sàng lọc nhanh người lao động có nguy cơ:
* **Chẩn đoán bằng AI:** bệnh nhân nhập thông tin lâm sàng (nghề nghiệp, phơi nhiễm, hút thuốc, triệu chứng, chức năng hô
  hấp, khám phổi…) và có thể kèm **phim X-quang ngực thẳng**; mô hình PG trả **tỷ lệ rủi ro**, so với ngưỡng của nhóm để
  cho nhãn **"Có nguy cơ" / "Nguy cơ thấp"**.
* **Theo dõi theo thời gian:** mỗi lần gửi được lưu thành một **lượt chẩn đoán** không sửa được, xem lại lịch sử và xuất
  phiếu kết quả PDF (phía web).
* **Bảo vệ dữ liệu y tế:** quản trị viên chỉ quản lý tài khoản và xem số liệu tổng hợp, **không** đọc được dữ liệu y tế
  của bệnh nhân; log không chứa thông tin cá nhân hay giá trị lâm sàng.

Hệ thống gồm ba repo; **repo này chứa backend Spring Boot và service AI FastAPI** (`predict/`, kèm trọng số mô hình để
chạy ngay):

| Repo | Nội dung |
| --- | --- |
| **silicosis-backend** (repo này) | Backend, service AI và cấu hình Docker chạy toàn hệ thống |
| [sillicosis-web](https://github.com/Hnim2910/sillicosis-web) | Giao diện web (Next.js) |
| [DO-AN-TOT-NGHIEP-E22-T02](https://github.com/Do-Trung-Quan/DO-AN-TOT-NGHIEP-E22-T02) | Nghiên cứu và huấn luyện mô hình AI (mã thí nghiệm, kết quả đánh giá) |

Muốn chạy hệ thống chỉ cần repo này và repo web; repo nghiên cứu mô hình không cần để chạy.

---

## ✨ 2. Tính năng chính (Key Features)

* 🔐 **Xác thực JWT & phân quyền:** access token 15 phút + refresh token 7 ngày **xoay vòng** (lưu dạng hash, phát hiện
  dùng lại token cũ → thu hồi mọi phiên); đăng nhập bằng **email hoặc số điện thoại**; khoá tạm 15 phút sau 5 lần sai;
  phân quyền `USER` (bệnh nhân) / `ADMIN` bằng `@PreAuthorize`.
* 📧 **Quên mật khẩu bằng OTP qua email:** mã 6 số (lưu BCrypt, hạn 5 phút, tối đa 5 lần thử, gửi lại sau 60 giây), email
  HTML tiếng Việt gửi bất đồng bộ; luôn trả cùng một thông báo để không lộ tài khoản có tồn tại hay không.
* 🩺 **Lượt chẩn đoán một request:** multipart gồm dữ liệu lâm sàng (JSON) và phim X-quang; kiểm tra từng trường theo
  `/schema` của mô hình, tự chép giới tính/năm sinh từ hồ sơ, xoá EXIF ảnh, chỉ lưu khi có kết quả (quá giờ thì lưu
  "Bị lỗi" và **thử lại** được trên chính lượt đó).
* 🧠 **Tích hợp mô hình PG:** xác suất đã hiệu chỉnh, ngưỡng theo nhóm có/không phim, điểm lâm sàng và điểm X-quang tách
  riêng, mức chú ý 6 vùng phổi, cảnh báo tiếng Việt; backend kiểm tra chặt phản hồi của mô hình.
* 🖼️ **Nhận diện ảnh không phải phim X-quang phổi:** loại ngay ảnh có màu, sau đó dùng mô hình tách phổi (PSPNet) để
  chặn ảnh không thấy phổi (`NOT_CHEST_XRAY`); phổi nhỏ, lệch hay phim xoay vẫn được chẩn đoán. Ngưỡng đo trên 400 phim
  thật + 400 biến thể: chặn 87/87 ảnh sai, chặn nhầm 0/750.
* ⏱️ **Tiến độ thật:** web gửi mã `X-Request-Id`, backend chuyển tới service AI và trả bước đang chạy (nhận diện ảnh, dò
  chữ, đặc trưng ảnh, tính điểm) — chỉ người gửi đọc được.
* 📊 **Thống kê cho quản trị viên:** tài khoản, số lượt, thời gian xử lý (trung vị, p95), tỉ lệ thành công, 7 ngày gần
  nhất, hoạt động theo giờ — chỉ số liệu tổng hợp.
* 👥 **Quản lý tài khoản:** danh sách có phân trang/tìm kiếm, tạo tài khoản bệnh nhân, khoá/mở khoá, xoá mềm.

---

## 🛠️ 3. Công nghệ sử dụng (Tech Stack)

| Hạng mục | Công nghệ |
| --- | --- |
| **Ngôn ngữ** | Java 21 (backend), Python 3.13 (service AI) |
| **Backend Framework** | Spring Boot 4.1 (Web MVC, Spring Security 7, OAuth2 Resource Server) |
| **Cơ sở dữ liệu** | PostgreSQL 17 (JSONB cho dữ liệu lâm sàng) |
| **ORM / Query** | Spring Data JPA (Hibernate), `JdbcClient` cho thống kê |
| **Quản lý schema** | Flyway (V1–V10), Hibernate `validate` |
| **Bảo mật** | JWT HS256, BCrypt, SHA-256 cho token |
| **Gửi email** | Spring Mail (SMTP Gmail), `@Async` sau commit |
| **Service AI** | FastAPI + Uvicorn, PyTorch, BioViL-T, torchxrayvision (PSPNet), RapidOCR |
| **Tài liệu API** | springdoc-openapi (Swagger UI) |
| **Kiểm thử** | JUnit 5, Mockito, Testcontainers (PostgreSQL), GreenMail, pytest |
| **DevOps & Proxy** | Docker, Docker Compose, Nginx (reverse proxy) |

---

## 📂 4. Cấu trúc thư mục (Project Structure)

```text
silicosis-backend/
├── src/main/java/com/sillicosis/backend/
│   ├── auth/                   # Đăng ký, đăng nhập, refresh/logout, quên mật khẩu (OTP)
│   ├── user/                   # Hồ sơ kiêm hồ sơ bệnh nhân, tiểu sử, quản lý tài khoản (ADMIN)
│   ├── prediction/             # Core: lượt chẩn đoán, gọi service AI, kiểm tra lâm sàng, tiến độ
│   ├── image/                  # Kiểm tra, xoá EXIF và lưu ảnh X-quang
│   ├── stats/                  # Thống kê tổng hợp cho quản trị viên
│   ├── mail/                   # Gửi email OTP HTML tiếng Việt
│   ├── config/                 # Security, CORS, cấu hình app.*, Swagger
│   └── common/                 # Định dạng lỗi thống nhất, phân trang, kiểm tra SĐT/mật khẩu
├── src/main/resources/
│   ├── application.yaml
│   └── db/migration/           # Flyway V1…V10
├── src/test/                   # Unit test + integration test (Testcontainers, GreenMail, AI giả)
├── predict/                    # Service AI FastAPI (mô hình PG)
│   ├── app/                    # main.py (API), pg.py, xray_check.py (nhận diện ảnh), progress.py (tiến độ)
│   ├── ml/pg/                  # Gói mô hình PG; trọng số trong mo_hinh_PG_noctx_web/ (~28 MB, có trong git)
│   ├── scripts/                # download_biovil.py: tải file BioViL-T (~105 MB) từ Hugging Face
│   ├── tests/
│   └── Dockerfile
├── deploy/                     # docker-compose.yml chạy toàn hệ thống + nginx.conf + .env.example
├── docs/                       # overview_BE.md, api-auth.md, api-predictions.md, ...
├── Dockerfile                  # Image backend
├── docker-compose.yml          # Môi trường dev: Postgres + Mailpit
└── .env.example
```

---

## ✅ 5. Yêu cầu hệ thống (Prerequisites)

### 🐳 Chạy bằng Docker (Khuyên dùng)
* **Docker Engine** 24+ và **Docker Compose** v2+
* RAM trống **≥ 6 GB** (mô hình AI chạy bằng CPU), đĩa trống ≥ 8 GB
* Hai repo đặt cạnh nhau: `silicosis-backend/` và `sillicosis-web/`
* **Internet ở lần build đầu:** tải thư viện, file BioViL-T (~105 MB) và trọng số tách phổi PSPNet (~273 MB). Trọng số mô
  hình PG đã có sẵn trong repo nên không cần chép thêm gì.

### 💻 Chạy thủ công trên máy (Development)
* **JDK** 21 (không cần cài Maven — dùng `mvnw`)
* **Docker Desktop** (Postgres + Mailpit cho dev, và để chạy test)
* **Python** 3.13 (service AI)
* **Node.js** 20+ (repo web)

---

## 🚀 6. Hướng dẫn Cài đặt & Khởi chạy (Getting Started)

### 🐳 Cách 1 — Chạy bằng Docker Compose (Khuyên dùng cho Production/Demo)

Toàn bộ hệ thống (Web, Backend, Service AI, PostgreSQL) được đóng gói đồng bộ. **Nginx** là cổng vào duy nhất tại cổng
`80`: `/api/**` tới backend, còn lại tới web — cùng một địa chỉ nên không cần cấu hình CORS.

1. **Clone mã nguồn (hai repo cạnh nhau):**
   ```bash
   git clone https://github.com/Hnim2910/silicosis-backend.git
   git clone https://github.com/Hnim2910/sillicosis-web.git
   ```

2. **Cấu hình biến môi trường:**
   ```bash
   cd silicosis-backend/deploy
   cp .env.example .env
   ```
   Điền tối thiểu `DB_PASSWORD`, `JWT_SECRET` (≥ 32 ký tự), `ADMIN_EMAIL`, `ADMIN_PASSWORD`, và tài khoản Gmail
   (`MAIL_USERNAME`, `MAIL_PASSWORD` = App Password) để gửi OTP quên mật khẩu.

3. **Khởi chạy hệ thống:**
   ```bash
   docker compose up -d --build
   ```
   *Lần đầu build mất khá lâu (tải PyTorch, file BioViL-T và trọng số tách phổi; trọng số PG được chép từ repo vào
   image). Flyway tự tạo schema, tài khoản quản trị được tạo từ `ADMIN_EMAIL` / `ADMIN_PASSWORD` khi backend khởi động.
   Service AI cần khoảng 1–3 phút để nạp mô hình; chờ `docker compose ps` báo `healthy` rồi mới gửi lượt chẩn đoán.*

4. **Truy cập ứng dụng:**
   * Web: **`http://localhost`** (hoặc cổng `HTTP_PORT`)
   * Tài khoản quản trị: email / mật khẩu đã đặt trong `deploy/.env`
   * Swagger UI: `http://localhost/swagger-ui.html`
   * Xem log: `docker compose logs -f backend predict`

> Muốn người ngoài truy cập: chạy trên VPS và trỏ tên miền, hoặc mở link công khai có HTTPS bằng Cloudflare Tunnel /
> ngrok tới cổng `HTTP_PORT`. Chỉ dùng **dữ liệu giả** khi demo công khai.

---

### 💻 Cách 2 — Chạy cục bộ phục vụ phát triển (Local Development)

**Chạy Backend:**
```bash
cd silicosis-backend
cp .env.example .env                    # điền DB_PASSWORD, JWT_SECRET, ADMIN_*, MAIL_*
# Postgres + Mailpit (hộp thư giả xem tại http://localhost:8025)
docker compose --env-file .env up -d
# Chạy Spring Boot (Flyway tự áp dụng migration)
./mvnw spring-boot:run                  # Windows: .\mvnw.cmd spring-boot:run
```

**Chạy Service AI:**
```bash
cd predict
python -m venv .venv
.venv/Scripts/python -m pip install -r requirements.txt      # macOS/Linux: .venv/bin/python
.venv/Scripts/python scripts/download_biovil.py              # tải BioViL-T (~105 MB), kiểm sha256
cp .env.example .env
.venv/Scripts/python -m uvicorn app.main:app --host 127.0.0.1 --port 8001
```
Kiểm tra `http://127.0.0.1:8001/health` có `"model_loaded": true`.

**Chạy kiểm thử:**
```bash
./mvnw test                                   # cần Docker (Testcontainers)
cd predict && .venv/Scripts/python -m pytest -q
```

Web: xem README của repo [sillicosis-web](https://github.com/Hnim2910/sillicosis-web).

---

## ⚙️ 7. Cấu hình Môi trường (Environment Variables)

Khi chạy Docker: `deploy/.env` (mẫu `deploy/.env.example`). Khi dev: `.env` ở thư mục gốc. Các biến quan trọng:

| Nhóm cấu hình | Tên biến | Mô tả | Giá trị mặc định |
| --- | --- | --- | --- |
| **Cơ sở dữ liệu** | `DB_URL` | Chuỗi kết nối PostgreSQL (dev) | `jdbc:postgresql://localhost:5432/silicocare` |
| | `DB_USER` / `DB_PASSWORD` | Tài khoản database | `silicocare` / *(bắt buộc)* |
| **Bảo mật** | `JWT_SECRET` | Khoá ký JWT, ≥ 32 ký tự (thiếu thì không khởi động) | *(bắt buộc)* |
| | `ADMIN_EMAIL` / `ADMIN_PASSWORD` | Tài khoản quản trị tạo khi khởi động | *(bắt buộc)* |
| **SMTP Mailer** | `MAIL_HOST` / `MAIL_PORT` | Máy chủ gửi mail | `smtp.gmail.com` / `587` (dev: Mailpit `localhost:1025`) |
| | `MAIL_USERNAME` / `MAIL_PASSWORD` | Tài khoản Gmail và App Password | — |
| | `MAIL_FROM` | Tên hiển thị người gửi | `SilicoCare <địa chỉ Gmail>` |
| **Service AI** | `PREDICT_BASE_URL` | Địa chỉ service AI | `http://localhost:8001` (Docker: `http://predict:8001`) |
| | `PREDICT_TIMEOUT` | Thời gian chờ mô hình; quá giờ lưu "Bị lỗi" | `45s` |
| | `CHECK_XRAY` | Từ chối ảnh không phải phim X-quang phổi | `true` |
| **Lưu trữ ảnh** | `APP_STORAGE_IMAGES_DIR` | Thư mục lưu phim X-quang | `~/.silicocare/images` (Docker: volume `/data/images`) |
| | `APP_IMAGE_MAX_UPLOAD_SIZE` | Dung lượng ảnh tối đa | `10MB` |
| **Web (Docker)** | `NEXT_PUBLIC_PREDICTION_TIMEOUT_MS` | Thời gian trình duyệt chờ một lượt (ms) | `60000` |

---

## 🔌 8. Tài liệu API chính (Core API Reference)

API REST thống nhất tại tiền tố `/api`, mọi endpoint (trừ `/api/auth/**`) cần `Authorization: Bearer <accessToken>`.
Đặc tả đầy đủ: Swagger UI (`/swagger-ui.html`), [docs/api-auth.md](docs/api-auth.md),
[docs/api-predictions.md](docs/api-predictions.md).

### Đăng nhập (POST `/api/auth/login`)
* **Payload:** `{"identifier": "email hoặc số điện thoại", "password": "..."}`
* **Response:** `accessToken` (JWT), `refreshToken`, thời hạn và thông tin người dùng (`role`: `USER` / `ADMIN`).

### Quên mật khẩu (POST `/api/auth/forgot-password` → `/verify-otp` → `/reset-password`)
* Gửi OTP 6 số qua email → đổi OTP lấy `resetToken` dùng một lần → đặt mật khẩu mới (thu hồi mọi phiên).

### Gửi lượt chẩn đoán (POST `/api/predictions`)
* **Payload:** `multipart/form-data` gồm `data` (`{"examDate": "...", "lamSang": {...}}`) và `file` (phim PNG/JPEG,
  tuỳ chọn); header tuỳ chọn `X-Request-Id` để theo dõi tiến độ.
* **Response:** `201` với `xacSuat`, `nguong`, `baoNguyCo`, điểm thành phần, `chuYVung`, `canhBao`. Ảnh không phải phim
  X-quang phổi → `400 NOT_CHEST_XRAY`.

### Tiến độ lượt đang chạy (GET `/api/predictions/progress/{requestId}`)
* **Response:** `{"stage": "received | check | ocr | features | scoring"}` — chỉ người gửi đọc được.

### Thống kê quản trị (GET `/api/admin/stats`)
* **Response:** số liệu tổng hợp 30 ngày (tài khoản, số lượt, thời gian xử lý, tỉ lệ thành công, theo ngày, theo giờ).

---

## 🤝 9. Quy ước đóng góp phát triển (Contributing)

1. **Kiến trúc theo tính năng:** Controller chỉ nhận dữ liệu và kiểm quyền, Service chứa nghiệp vụ, vào/ra bằng **DTO**
   (không trả entity); lỗi nghiệp vụ ném `ApiException` với `code` rõ ràng; không có quyền thì trả `404`.
2. **Quy tắc thay đổi Database:** Hibernate chỉ `validate`; mọi thay đổi schema phải qua **file migration Flyway mới**
   (`V<n+1>__mo_ta.sql`), không sửa migration đã chạy.
3. **Dữ liệu y tế:** không log mật khẩu, OTP, token, SĐT, họ tên, giá trị lâm sàng hay điểm số; không commit `.env`, mật
   khẩu SMTP hay dữ liệu bệnh nhân thật; chỉ dùng dữ liệu giả trong test.
4. **Commit Code:** branch riêng (không làm trên `main`), commit nhỏ, chạy `./mvnw test` trước khi đẩy.

---

## 📜 10. Giấy phép (License)

Dự án là **đồ án tốt nghiệp**, hiện chưa công bố giấy phép mã nguồn mở. Kèm theo mã nguồn là gói trọng số mô hình PG
(~28 MB, chỉ gồm tham số mô hình và thống kê chuẩn hoá) để chạy lại hệ thống; **dữ liệu huấn luyện không được phân phối**.
File BioViL-T là của Microsoft, tải từ Hugging Face theo giấy phép của tác giả.

---

## 👩‍💻 11. Thành viên dự án & Người hướng dẫn (Team & Mentors)

* **Nhóm đồ án:** `E22_Nhóm 2`
* **Thành viên:** `Đỗ Trung Quân · Trần Nhật Minh · Ngô Vũ Minh Quý`
* **Email liên hệ:** `quantrungdo198@gmail.com`
* **Giảng viên hướng dẫn:** `Nguyễn Trọng Khánh`

---

<p align="center"><i>🫁 SilicoCare — Hỗ trợ sàng lọc sớm bệnh bụi phổi silic cho người lao động.</i></p>
