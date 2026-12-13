# SilicoCare API — Lượt chẩn đoán

Base URL dev: `http://localhost:8080` · Swagger UI: `/swagger-ui.html` (nhóm **Lượt chẩn đoán**) · OpenAPI JSON: `/v3/api-docs`

Mọi endpoint đều cần đăng nhập (`Authorization: Bearer <accessToken>`). Định dạng lỗi, token, vai trò và hồ sơ: xem [api-auth.md](api-auth.md).

## 1. Khái niệm

**Một lượt chẩn đoán** = một lần người dùng gửi thông tin lâm sàng, có thể kèm một phim X-quang. Mỗi lượt gồm:
- đầu vào: ngày khám, `lamSang` (không còn tỉnh), ảnh (nếu có);
- kết quả của **mô hình PG-noctx** (nhãn `ketqua` = phim được đọc là nghi bụi phổi silic; bản không dùng tỉnh), xem
  [predict/README.md](../predict/README.md).

Tất cả nằm trên **một dòng** của bảng `predictions`.

- **Không sửa được.** Đổi bất kỳ thông tin nào thì tạo lượt mới.
- **Model chạy ngay khi gửi.** Lượt chỉ được lưu khi mô hình trả kết quả (`SUCCESS`), hoặc khi quá `PREDICT_TIMEOUT` (mặc định 45 giây): khi đó lượt được lưu với `status = FAILED`, `errorCode = PREDICT_TIMEOUT` (web hiện nhãn "Bị lỗi"). Các lỗi khác của service AI **không tạo lượt nào**, API trả lỗi để người dùng gửi lại (mục 6). Chỉ lượt `FAILED` mới được **thử lại**, và kết quả mới ghi đè ngay trên lượt đó.
- Nếu người dùng tải lại trang trong lúc chờ, request ở backend vẫn chạy tới khi có kết quả hoặc hết giờ, rồi lưu theo đúng quy tắc trên (web hỏi xác nhận trước khi rời trang).
- **Quyền:** chỉ chủ lượt chẩn đoán. Người khác, **kể cả `ADMIN`**, nhận **404** như khi không tồn tại (ADMIN chỉ quản lý tài khoản và xem thống kê tổng hợp, xem [api-auth.md](api-auth.md) mục 7–8).
- Đây là công cụ **sàng lọc thử nghiệm, không phải chẩn đoán**.
- **Kết quả = xác suất + ngưỡng + nhãn.** Mô hình trả xác suất đã hiệu chỉnh và ngưỡng sàng lọc của nhóm lượt khám:

  | Nhóm | Ngưỡng | Nhãn |
  |---|---|---|
  | Có phim X-quang (`co_phim`) | 0,1627 | `baoNguyCo = true` ("Có nguy cơ") khi `xacSuat ≥ nguong`, ngược lại `false` ("Nguy cơ thấp") |
  | Không phim (`khong_phim`) | 0,0631 | như trên |

  Ngưỡng chọn theo quy tắc Youden (cân bằng độ nhạy và độ đặc hiệu) trên dữ liệu dev, theo báo cáo
  `PAG/results_v3/tuan8_nguong_noctx/BAO_CAO.md`. Backend không tự đặt ngưỡng: lưu đúng `nguong` và `baoNguyCo` mô hình trả.

## 2. Endpoint

| Method | Path | Mô tả | Thành công |
|---|---|---|---|
| POST | `/api/predictions` | Gửi một lượt chẩn đoán (multipart) | 201 `PredictionResponse` + header `Location` |
| GET | `/api/predictions?page=0&size=20` | Lượt chẩn đoán của tôi, mới nhất trước | 200 `PageResponse<PredictionResponse>` |
| GET | `/api/predictions/{id}` | Chi tiết | 200 `PredictionResponse` |
| GET | `/api/predictions/{id}/image` | Nội dung ảnh X-quang | 200 `image/png` hoặc `image/jpeg` |
| GET | `/api/predictions/progress/{requestId}` | Bước đang chạy của lượt gửi kèm header `X-Request-Id` (mục 3) | 200 `{"stage": …}` |
| POST | `/api/predictions/{id}/retry` | Chạy lại model cho lượt `FAILED` | 200 `PredictionResponse` |
| DELETE | `/api/predictions/{id}` | Xoá mềm | 204 |

Danh sách sắp theo `examDate` rồi `createdAt`, giảm dần. `size` nhận giá trị 1–100.

## 3. `POST /api/predictions`

Request là `multipart/form-data`, gồm hai phần:

| Phần | Kiểu | Nội dung |
|---|---|---|
| `data` | `application/json` | `{"examDate": "2026-11-01", "lamSang": {...}}`; có thể bỏ nếu chỉ gửi ảnh |
| `file` | `image/png` hoặc `image/jpeg` | Phim X-quang ngực thẳng, không bắt buộc |

Phải có ảnh hoặc ít nhất một giá trị lâm sàng. Nếu không, request bị từ chối với `EMPTY_SUBMISSION`.

- `examDate`: để trống thì lấy ngày gửi. Không được ở tương lai, không được trước ngày sinh trong hồ sơ.
- `lamSang`: object phẳng `{tên_cột: giá_trị}`. Tên cột và mã danh mục theo `GET /schema` của service AI (bản PG-noctx). Backend kiểm theo đó:
  - **Cột không có trong mô hình bị từ chối**, kể cả `tinh` (mô hình PG-noctx không dùng tỉnh) và các cột không thuộc mô hình như `fvc`, `fev1`, `gaenler` → lỗi "Trường không có trong mô hình.".
  - **Cột do mô hình tự tính bị từ chối:** `bmi`, `fev1_fvc`, `cviec_lv`, `pxuong_lv`, `cviec1_lv`, `cviec2_lv`.
  - Số có thể gửi dạng số hoặc chuỗi có dấu phẩy, ví dụ `"3,5"`.
  - Cột danh mục phải là **đúng một mức** mô hình đã học, hoặc **một nhãn trong codebook của bộ dữ liệu gốc** (bảng nhãn đã nhúng sẵn trong `ClinicalValidator`), viết không dấu, ví dụ `"Co"`, `"Khong"`, `"Dom mau"`. Nhãn codebook quá hiếm để mô hình học thành mức riêng (VD `"Dom mau"`, `"Khong can doi"`, `"Go vang"`) được mô hình đọc là "có ghi nhưng không nhận ra", giống lúc học. Số `1`, chuỗi `"1"` và `"1.0"` đều khớp mức `"1"`.
  - Riêng 6 cột `benhhh`, `tsnoi`, `tsngoai`, `n1`, `n2`, `n3` (tiền sử bệnh và ô "ghi rõ" của câu trả lời "Khác") nhận **cả chữ tự nhập** (≤ 500 ký tự): mô hình đọc chữ lạ là "có ghi nhưng không nhận ra".
  - Cột chữ tự do dài tối đa 500 ký tự.
  - `null` hoặc `""` nghĩa là bỏ trống. API không bắt buộc cột nào (web tự bắt buộc các câu triệu chứng chính và hút thuốc).
  - Tối đa 200 cột và 32 KB (`APP_PREDICTION_LAM_SANG_MAX_SIZE`).
  - Nếu service AI chưa chạy lúc gửi, backend không kiểm được cột. Khi đó service AI vẫn kiểm lại lúc chẩn đoán; nếu sai thì API trả 400 `PREDICT_INVALID_INPUT` và không lưu lượt nào.
- **Năm sinh lấy từ hồ sơ.** Nếu hồ sơ có `birthDate` thì backend ghi `namsinh` = năm sinh, ghi đè giá trị client gửi.
- **Giới tính:** lấy theo hồ sơ (web khoá ô này): `MALE`/`FEMALE` → `"Nam"`/`"Nu"`, ghi đè giá trị client gửi. Hồ sơ chưa có giới tính (hoặc `OTHER`) thì giữ giá trị client gửi.
- Tiểu sử (`tieuSu` của hồ sơ) **không** được backend tự chép; web/app điền sẵn vào form rồi gửi trong `lamSang`. Mỗi lượt lưu nguyên `lamSang` của lúc gửi, nên sửa hồ sơ về sau không làm đổi lượt cũ.
- **Ảnh:**
  - Service AI kiểm tra ảnh có phải phim X-quang phổi không ngay khi chẩn đoán; không phải thì trả `400 NOT_CHEST_XRAY` và không lưu lượt (mục 6).
  - Định dạng xét theo nội dung tệp, không theo tên.
  - Tối đa 10 MB, cạnh ngắn ≥ 256 px, mỗi chiều ≤ 8000 px.
  - Ảnh được giải mã rồi mã hoá lại để xoá EXIF, lưu ở thư mục `APP_STORAGE_IMAGES_DIR` với tên tệp ngẫu nhiên.
  - Gửi lại cùng một phim cho lượt khác vẫn được.

Ví dụ với `curl` (dữ liệu giả):

```bash
curl -X POST http://localhost:8080/api/predictions \
  -H "Authorization: Bearer $TOKEN" \
  -F 'data={"examDate":"2026-11-01","lamSang":{"ho":"Co","fvctt":"3,2"}};type=application/json' \
  -F 'file=@phim.png;type=image/png'
```

Ví dụ với JavaScript (web):

```js
const form = new FormData();
form.append("data", new Blob([JSON.stringify({ examDate, lamSang })], { type: "application/json" }));
if (file) form.append("file", file);
fetch("/api/predictions", { method: "POST", headers: { Authorization: `Bearer ${token}` }, body: form });
```

**Tiến độ thật (tuỳ chọn).** Web tạo một mã `requestId` (UUID; 8–64 ký tự chữ, số, gạch ngang) cho mỗi lần gửi, đặt trong
header `X-Request-Id` của `POST /api/predictions`, rồi trong lúc chờ gọi `GET /api/predictions/progress/{requestId}`
(khoảng 0,5 giây một lần). Trả `{"stage": "…"}` với `stage` là bước đang chạy: `received` (nhận, kiểm tra dữ liệu),
`check` (nhận diện ảnh), `ocr` (dò chữ, cắt phổi), `features` (đặc trưng ảnh), `scoring` (tính điểm); lượt không ảnh chỉ có
`received` và `scoring`. Bước không xác định (chưa có, đã xong, mã lạ hoặc **của người khác**) cho `stage` rỗng và vẫn trả
200, để không lộ mã nào đang chạy. Chỉ để hiển thị: bỏ header thì chẩn đoán vẫn chạy bình thường.

Thời gian phản hồi phụ thuộc service AI: chỉ lâm sàng khoảng 0,1 giây; có ảnh khoảng 10–20 giây trên CPU (đo trên máy dev: tách phổi PSPNet ~3–7 giây, dò chữ trên phim bằng OCR ~8 giây, phần còn lại không đáng kể). Service xử lý tuần tự từng ảnh, nên hai người gửi ảnh cùng lúc thì người sau phải chờ thêm. Tối đa `PREDICT_TIMEOUT` (45 giây); quá thời gian này lượt được lưu là `FAILED` / `PREDICT_TIMEOUT`.

## 4. `PredictionResponse`

Ví dụ dưới đây dùng dữ liệu giả:

```json
{
  "id": "0c7f1f7e-2f0b-4a8e-9a55-3c1e0d6c1b11",
  "user": { "id": "5bb190d9-…", "code": "BN-000012", "fullName": "Nguyễn Văn A" },
  "examDate": "2026-11-01",
  "lamSang": { "ho": "Co", "fvctt": "3,2", "gioitinh": "Nam", "namsinh": 1975 },
  "image": { "contentType": "image/png", "sizeBytes": 812345, "width": 2048, "height": 2048 },
  "status": "SUCCESS",
  "errorCode": null,
  "xacSuat": 0.55,
  "nguong": 0.1627,
  "baoNguyCo": true,
  "xacSuatLamSang": 0.04,
  "nguongLamSang": 0.0631,
  "xacSuatAnh": 0.62,
  "xacSuatTheoFold": [0.5, 0.6, 0.55, 0.52, 0.58],
  "coAnh": true,
  "chuYVung": { "RU": 0.2, "RM": 0.15, "RL": 0.1, "LU": 0.25, "LM": 0.18, "LL": 0.12 },
  "canhBao": ["…câu cảnh báo tiếng Việt do mô hình sinh…"],
  "modelName": "PG ketqua",
  "modelVersion": "68b803152d39",
  "createdAt": "2026-11-18T03:00:00Z",
  "updatedAt": "2026-11-18T03:00:00Z",
  "experimental": true,
  "disclaimer": "Công cụ hỗ trợ sàng lọc thử nghiệm, không phải chẩn đoán; không thay thế đánh giá của bác sĩ."
}
```

| Trường | Ý nghĩa |
|---|---|
| `xacSuat` | Xác suất `ketqua` = 1, từ 0 đến 1, đã hiệu chỉnh (Platt: chỉnh để con số gần với tỉ lệ thực tế), là trung bình các mô hình fold |
| `nguong` | Ngưỡng sàng lọc của nhóm lượt này: 0,1627 khi có phim, 0,0631 khi không phim |
| `baoNguyCo` | `true` = "Có nguy cơ" (`xacSuat ≥ nguong`), `false` = "Nguy cơ thấp". Backend kiểm nhãn khớp phép so sánh; sai → `PREDICT_BAD_RESPONSE` |
| `xacSuatLamSang`, `nguongLamSang` | Chỉ lượt có phim: điểm của cùng mô hình chạy **không kèm ảnh** (đúng như một lượt chỉ lâm sàng với cùng thông tin) và ngưỡng nhóm không phim (0,0631) để so. Không quyết định nhãn |
| `xacSuatAnh` | Chỉ lượt có phim, **thử nghiệm**: điểm của cùng mô hình chạy với ảnh và **bỏ trống toàn bộ lâm sàng**. Mô hình chưa học kiểu đầu vào này; không có ngưỡng, chưa được kiểm chứng. Chỉ để tham khảo, không quyết định nhãn |
| `xacSuatTheoFold` | Xác suất của từng mô hình fold (mỗi mô hình học trên một phần dữ liệu khác nhau). Độ chênh giữa chúng cho thấy kết quả dao động bao nhiêu |
| `coAnh` | Lượt này có dùng ảnh hay không. Luôn bằng `image != null` |
| `chuYVung` | Chỉ có khi có ảnh: mức chú ý của mô hình lên 6 vùng phổi `RU RM RL LU LM LL` (phải/trái × trên/giữa/dưới), tổng = 1. **Chỉ để tham khảo, không phải bản đồ tổn thương.** Không có ảnh thì là `null` |
| `canhBao` | Danh sách câu tiếng Việt nên hiện cho người dùng, ví dụ về chất lượng ảnh. Có thể rỗng |

- Web hiển thị nhãn và % cho mọi lượt thành công. Lượt có phim hiện 3 điểm: điểm ảnh X-quang (`xacSuatAnh`, thử nghiệm), điểm lâm sàng (`xacSuatLamSang` so với `nguongLamSang`) và điểm ghép (`xacSuat` so với `nguong`, quyết định nhãn).
- `xacSuatLamSang`, `nguongLamSang`, `xacSuatAnh` là `null` với lượt không phim, và với lượt có phim tạo trước migration V9 (khi đó web chỉ hiện điểm ghép).
- Các trường cũ `pLamSang`, `baoNguyCoLamSang`, `pAnh`, `pGhep`, `nguongGhep`, `baoNguyCoGhep`, `ketLuanCuoi` đã bỏ (migration V7). `nguongLamSang` được dùng lại từ V9 với nghĩa mới ở trên.
- `status = FAILED` thì chỉ có `errorCode`; `xacSuat`, `nguong`, `baoNguyCo`, `xacSuatLamSang`, `nguongLamSang`, `xacSuatAnh`, `xacSuatTheoFold`, `chuYVung`, `canhBao` đều là `null`.
- Trường có giá trị `null` có thể không xuất hiện trong JSON.

## 5. Thử lại: `POST /api/predictions/{id}/retry`

- Chạy lại model với **đúng** `lamSang` và ảnh đã lưu của lượt đó.
- Có kết quả hoặc lại hết giờ: ghi đè trên chính lượt đó (`updatedAt` đổi). Không tạo lượt mới.
- Lỗi khác của service AI: trả lỗi như khi gửi mới (mục 6), lượt giữ nguyên.
- Lượt đã `SUCCESS` → 409 `PREDICTION_NOT_FAILED`.
- Tắt chẩn đoán (`PREDICT_ENABLED=false`) → 503 `PREDICT_DISABLED`.

## 6. Mã lỗi

**Lỗi của request** (không tạo lượt nào):

| HTTP | `code` | Khi nào |
|---|---|---|
| 400 | `EMPTY_SUBMISSION` | Không có ảnh và không có giá trị lâm sàng nào |
| 400 | `VALIDATION_FAILED` | `fieldErrors` theo khoá `examDate`, `lamSang` hoặc `lamSang.<cột>`: cột không có trong mô hình (kể cả `tinh`), cột mô hình tự tính, mã danh mục sai, không phải số, chữ > 500 ký tự… |
| 400 | `INVALID_IMAGE` | Ảnh hỏng hoặc kích thước không hợp lệ |
| 400 | `BAD_REQUEST` | Phần `data` không phải JSON hợp lệ |
| 403 | `ACCOUNT_DISABLED` | Tài khoản bị khoá |
| 404 | `PREDICTION_NOT_FOUND` | Không có, đã xoá, hoặc không phải của bạn |
| 409 | `PREDICTION_NOT_FAILED` | Thử lại một lượt đã thành công |
| 413 | `IMAGE_TOO_LARGE` | Ảnh vượt dung lượng |
| 415 | `UNSUPPORTED_IMAGE_TYPE` | Ảnh không phải PNG/JPEG |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | Không gửi multipart, hoặc phần `data` không phải `application/json` |
| 503 | `PREDICT_DISABLED` | Gửi hoặc thử lại khi chức năng chẩn đoán đang tắt (`PREDICT_ENABLED=false`) |

**Lỗi của service AI, không tạo lượt nào** (khi thử lại: lượt giữ nguyên):

| HTTP | `code` | Ý nghĩa |
|---|---|---|
| 503 | `PREDICT_UNAVAILABLE` | Không kết nối được service AI, hoặc service trả lỗi 5xx (VD 503 `MODEL_NOT_LOADED`: chưa nạp mô hình PG) |
| 502 | `PREDICT_BAD_RESPONSE` | Service trả dữ liệu không hợp lệ (xác suất ngoài 0–1, `coAnh`/`nhom` không khớp việc có gửi ảnh, thiếu ngưỡng, `baoNguyCo` không khớp `xacSuat ≥ nguong`, lượt có phim chỉ gửi một phần trong `xac_suat_lam_sang` / `nguong_lam_sang` / `xac_suat_anh`; thiếu cả ba (service bản cũ) thì vẫn nhận, lượt không có các điểm này…) hoặc thiếu `X-Model-Version` |
| 400 | `NOT_CHEST_XRAY` | Ảnh hoàn toàn không phải phim X-quang phổi: mô hình tách phổi không thấy rõ lá phổi nào (kể cả khi xoay ảnh). Phổi nhỏ, lệch hay một bên mờ vẫn được chẩn đoán. Web quay về bước chọn ảnh |
| 400 | `PREDICT_IMAGE_REJECTED` | Service từ chối ảnh vì lý do khác (lỗi 4xx khác 422) |
| 400 | `PREDICT_INVALID_INPUT` | Service báo lâm sàng sai (422); xảy ra khi backend chưa lấy được `/schema` lúc kiểm |

**Lượt được lưu với `status = FAILED`** (HTTP 201 khi gửi, 200 khi thử lại):

| `errorCode` | Ý nghĩa |
|---|---|
| `PREDICT_TIMEOUT` | Mô hình không trả kết quả trong `PREDICT_TIMEOUT` (45 giây) |
| `PREDICT_IMAGE_UNREADABLE` | Không đọc lại được tệp ảnh đã lưu khi thử lại |
| `PREDICT_UNAVAILABLE`, `PREDICT_DISABLED`, … | Chỉ còn ở các lượt tạo trước quy tắc này |

## 7. Riêng tư

- Log chỉ ghi id lượt, trạng thái, mã lỗi và thời gian xử lý. Log không ghi xác suất, giá trị lâm sàng hay nội dung ảnh.
- Ảnh được xoá EXIF trước khi lưu. Xoá lượt chẩn đoán là xoá mềm, nên tệp ảnh vẫn được giữ cùng bản ghi.
- `GET /{id}/image` trả header `Cache-Control: private, no-store`.
- Lịch sử schema: migration V7 chuyển sang mô hình PG và xoá các lượt thử của mô hình thử nghiệm trước đó; V8 xoá các lượt PG chưa có ngưỡng/nhãn và bỏ `tinh` khỏi tiểu sử. Tệp ảnh cũ trên đĩa không bị xoá tự động. Cơ sở dữ liệu tạo mới từ đầu không bị ảnh hưởng.
