# Service chẩn đoán (thử nghiệm) — mô hình PG-noctx, nhãn `ketqua`

Service FastAPI nội bộ. Backend Spring gọi nó để sàng lọc bụi phổi silic từ **thông tin lâm sàng** (không dùng tỉnh), có thể kèm **phim X-quang ngực thẳng**.

> **Công cụ hỗ trợ sàng lọc, không thay thế bác sĩ.** Kết quả là xác suất kèm ngưỡng sàng lọc và nhãn "Có nguy cơ" / "Nguy cơ thấp".

Mọi lượt chẩn đoán chỉ dùng mô hình PG. Các mô hình thử nghiệm trước đó đã bị bỏ (xem mục "Route đã bỏ" bên dưới).

## Mô hình PG

- Nhãn `ketqua`: phim được đọc là nghi bụi phổi silic.
- Kiến trúc: Graph Transformer gồm 6 vùng phổi trên ảnh, 6 nhóm lâm sàng và 1 nút tổng hợp. Bản **noctx**: nút tỉnh bị tắt (`cau_hinh_chung.json` → `bien_the.use_ctx = false`), `tinh` gửi lên bị bỏ qua kèm cảnh báo.
- Đầu ra là **xác suất đã hiệu chỉnh** (Platt: chỉnh để con số gần với tỉ lệ thật), lấy trung bình 5 mô hình fold × 3 seed.
- **Ngưỡng theo nhóm** (`cau_hinh_chung.json` → `nguong`, quy tắc Youden chọn trên dev): có phim **0,1627**, không phim **0,0631**. `bao_nguy_co = xac_suat ≥ nguong`. Service từ chối nạp gói còn dùng tỉnh hoặc thiếu ngưỡng.
- `ml/pg/MO_TA_API.md` là tài liệu sinh tự động kèm gói mô hình, viết cho bản có dùng tỉnh và chưa có ngưỡng. Chỉ dùng nó để tra **danh sách giá trị của từng trường** (mục 4); phần ngưỡng và tỉnh lấy theo README này.

### Đặt mô hình ở đâu

Gói `ml/pg/` là gói xuất mô hình PG-noctx của nhóm ML (thư mục `PAG/xuat_app_pg` trong repo nghiên cứu [DO-AN-TOT-NGHIEP-E22-T02](https://github.com/Do-Trung-Quan/DO-AN-TOT-NGHIEP-E22-T02)). **Không sửa** `du_doan_pg.py`, `mo_hinh_pg.py`, `nghe.py` hay `xu_ly_anh.py`. `MoHinhPG()` tự kiểm sha256 từng file trọng số.

```
predict/ml/pg/
├── du_doan_pg.py, mo_hinh_pg.py, nghe.py, xu_ly_anh.py, requirements.txt, MO_TA_API.md   (mã của gói, trong git)
├── mo_hinh_PG_noctx_web/                   trọng số PG-noctx, ~28 MB                      (trong git)
│   ├── cau_hinh_chung.json
│   └── fold0 … fold4/  (seed0-2.pt, ma_hoa_anh.npz, ma_hoa_lam_sang.json, platt.json, cau_hinh.json)
└── biovil_t_image_model_proj_size_128.pt   ~105 MB, BioViL-T gốc của Microsoft            (KHÔNG trong git, tự tải)
```

Trọng số PG chỉ gồm tham số mô hình và thống kê chuẩn hoá (trung bình, độ lệch, PCA), **không chứa dữ liệu bệnh nhân**, nên đã được đưa vào git để clone về là chạy được.

Hai file lớn còn lại không nằm trong git, đều tải tự động:
- **BioViL-T** (~105 MB, vượt giới hạn 100 MB của GitHub): chạy `python scripts/download_biovil.py` (tải từ Hugging Face `microsoft/BiomedVLP-BioViL-T`, kiểm sha256, đã có thì bỏ qua). Dockerfile gọi sẵn lệnh này lúc build. Chỉ cần khi gửi ảnh; lâm sàng thì không cần.
- **PSPNet tách phổi** (~273 MB): do `torchxrayvision` tự tải về `~/.torchxrayvision` ở lần đầu (Dockerfile tải sẵn lúc build). Máy không có mạng thì chép sẵn thư mục đó.

File `ml/pg/kiem_tra.py` là script đối chiếu trên máy huấn luyện, cần dữ liệu huấn luyện không có trong repo, nên **không chạy được** ở đây; service không dùng nó.

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `PG_DIR` | `ml/pg` | Thư mục gói PG (tương đối tính từ `predict/`, hoặc tuyệt đối) |
| `PG_WEIGHTS` | `mo_hinh_PG_noctx_web` | Thư mục trọng số trong `PG_DIR` |
| `BIOVIL_PATH` | `ml/pg/biovil_t_image_model_proj_size_128.pt` | File BioViL-T gốc |
| `PRELOAD_PG_IMAGE` | `true` | `true`: nạp phần xử lý ảnh (PSPNet + BioViL-T + OCR) lúc khởi động. `false`: nạp ở lần gửi ảnh đầu tiên. Nạp lỗi thì PG chỉ lâm sàng vẫn chạy |
| `CHECK_XRAY` | `true` | `true`: từ chối ảnh hoàn toàn không phải phim X-quang phổi (`400 NOT_CHEST_XRAY`), xem `app/xray_check.py`. Chỉ tắt khi test bằng ảnh giả |
| `DEVICE` | `auto` | `auto` (cuda nếu có) / `cpu` / `cuda` |
| `MAX_UPLOAD_MB` | `10` | Dung lượng ảnh tối đa |
| `MAX_CLINICAL_KB` | `64` | Dung lượng JSON lâm sàng tối đa |

`app/pg.py` nạp gói PG tách riêng (không thêm `ml/pg` vào `sys.path` chung), để file `nghe.py` của gói không đụng module khác. Test `test_pg_isolated_import` kiểm chuyện này.

### API PG

**`GET /progress/{request_id}`** trả `{"stage": …}`: bước đang chạy của lượt `/predict/pg` gửi kèm header `X-Request-Id` (`received`, `check`, `ocr`, `features`, `scoring`; `null` khi chưa có). Lưu trong bộ nhớ, tự dọn sau 10 phút, chỉ có tên bước. Mỗi lượt cũng ghi log thời gian từng bước (`PG stages (s): {...}`).

**`GET /health`** trả `{status, model_loaded, image_model_loaded, device, model_version, model_name}` của PG. Kết quả đúng phải có `"model_loaded": true`; `image_model_loaded` = phần xử lý ảnh đã nạp chưa.

**`GET /schema`** trả các trường sau (Spring dùng để kiểm `lamSang` trước khi lưu; chưa nạp mô hình → 503):
- `required`: `[]` (không cột nào bắt buộc);
- `nguong`: `{"co_phim": 0.1627, "khong_phim": 0.0631}`;
- `kind`: kiểu từng cột, `so` = số, `muc` = danh mục, `chu` = chữ;
- `levels`: các mức mô hình nhận ra cho cột danh mục;
- `derived`: các cột mô hình tự tính.

**`POST /predict/pg`** nhận multipart. Service đọc ảnh từ bytes trong bộ nhớ và **không** ghi xuống đĩa.
- phần `lam_sang`: chuỗi JSON `{tên_cột: giá_trị}` (không cần `tinh`);
- phần `file`: ảnh phim ngực thẳng PNG/JPEG. **Tuỳ chọn**: bỏ phần này thì mô hình chỉ dùng lâm sàng.

```json
{"gioitinh":"Nam","namsinh":1975,"cviec":"cong nhan nghien da","ho":"Co","fvctt":"3,2"}
```

Response (số ví dụ):

```json
{"nhan":"ketqua","xac_suat":0.31,"xac_suat_theo_fold":[0.29,0.33,0.30,0.32,0.31],"co_anh":true,
 "nhom":"co_phim","nguong":0.1627,"bao_nguy_co":true,
 "xac_suat_lam_sang":0.04,"nguong_lam_sang":0.0631,"xac_suat_anh":0.62,
 "chu_y_vung":{"RU":0.2,"RM":0.15,"RL":0.1,"LU":0.25,"LM":0.18,"LL":0.12},
 "qa_anh":{"dao_am":false,"du_phoi":true,"phoi_R":0.18,"phoi_L":0.16,"ti_le_LR":0.9,"cham_mep":false,"ocr":true,"vung_rong":[]},
 "canh_bao":[],"canh_bao_dau_vao":[],"disclaimer":"Kết quả thử nghiệm, không thay thế chẩn đoán của bác sĩ.",
 "experimental":true,"mo_hinh":"PG không dùng tỉnh (...)","model_name":"PG ketqua: ...","model_version":"454ecf8fd45b"}
```

Ý nghĩa các khoá:
- `xac_suat`: xác suất `ketqua` = 1, từ 0 đến 1.
- `nhom`: `co_phim` khi gửi ảnh, `khong_phim` khi không. `nguong`: ngưỡng của nhóm đó. `bao_nguy_co`: `true` = "Có nguy cơ".
- `xac_suat_lam_sang`, `nguong_lam_sang`: chỉ khi gửi ảnh (không ảnh thì `null`). Điểm của cùng mô hình chạy không kèm ảnh, bằng đúng `xac_suat` của lượt chỉ lâm sàng với cùng thông tin; ngưỡng là ngưỡng nhóm `khong_phim`.
- `xac_suat_anh`: chỉ khi gửi ảnh, **thử nghiệm**. Cùng mô hình chạy với ảnh và bỏ trống toàn bộ lâm sàng. Mô hình chưa học kiểu đầu vào này: không có ngưỡng, chưa kiểm chứng. Ảnh chỉ xử lý một lần; hai điểm phụ dùng lại đặc trưng ảnh, thêm khoảng 0,2 giây.
- `xac_suat_theo_fold`: 5 xác suất của 5 mô hình fold. Độ chênh giữa chúng cho thấy các mô hình có đồng ý với nhau hay không.
- `chu_y_vung`: chỉ có khi gửi ảnh, còn không thì là `null`. Đây là tỉ lệ chú ý của mô hình lên 6 vùng, tổng bằng 1. **Chỉ để tham khảo**, không phải bản đồ tổn thương.
- `qa_anh`: kết quả kiểm tra ảnh. `null` khi không gửi ảnh.
- `canh_bao`: các câu tiếng Việt do mô hình sinh, nên hiện nguyên cho người dùng. Ví dụ: không thấy đủ hai phổi; ảnh bị đảo âm bản.
- `canh_bao_dau_vao`: các trường bị bỏ qua hoặc không nhận ra (xem bảng dưới). Không chặn chẩn đoán. Spring không lưu trường này, vì Spring đã chặn các trường hợp đó từ trước (xem dưới).
- Header `X-Model-Name: PG ketqua` và `X-Model-Version`: 12 ký tự hex đầu của sha256 file `cau_hinh_chung.json`.

**Kiểm đầu vào.** Lỗi chặn trả 422 `INVALID_INPUT`, kèm `errors[]`. Cảnh báo thì không chặn và nằm trong `canh_bao_dau_vao[]`.

| Trường hợp | Kết quả | `error` |
|---|---|---|
| Cột số không đọc được | 422 | `NOT_A_NUMBER` |
| Giá trị là object, mảng hoặc true/false | 422 | `INVALID_TYPE` |
| Chữ dài quá 500 ký tự | 422 | `TOO_LONG` |
| Cột không có trong mô hình (kể cả `tinh`) | bỏ qua, cảnh báo | `UNKNOWN_FIELD_IGNORED` |
| Gửi `bmi`, `fev1_fvc`, `*_lv` | bỏ qua (mô hình tự tính), cảnh báo | `DERIVED_FIELD_IGNORED` |
| Cột danh mục có giá trị ngoài danh sách | **vẫn gửi** (mô hình coi là "có ghi nhưng không nhận ra"), cảnh báo kèm `allowed` | `UNRECOGNIZED_VALUE` |

Ở service này, giá trị danh mục lạ, cột lạ và cột tự tính chỉ cảnh báo chứ không trả 422, vì gói gốc định nghĩa cách xử lý cho chúng. **Backend Spring chặt hơn:** `ClinicalValidator` từ chối (400 `VALIDATION_FAILED`) cột không có trong mô hình, cột tự tính và giá trị danh mục ngoài `levels`, trước khi gọi service này.

Lỗi ảnh:
- `400 INVALID_IMAGE`: ảnh hỏng, hoặc gửi phần `file` rỗng;
- `400 UNSUPPORTED_FORMAT`;
- `400 NOT_CHEST_XRAY`: ảnh không phải phim X-quang phổi. **Bước 1 (vài mili giây, trước cả khi chờ lượt khác): ảnh có hơn 5% điểm ảnh mang màu rõ (chênh kênh màu > 30) bị loại ngay.** Bước 2: kiểm tra ngay sau bước tách phổi PSPNet (dùng chung kết quả với mô hình, không tốn thêm thời gian): chặn khi không thấy rõ lá phổi nào (lá phổi "thấy rõ" = chiếm ≥ 2% ảnh và độ chắc trung bình ≥ 0,72), kể cả sau khi thử xoay 90°/270°. Để ảnh sai bị loại nhanh: lượt đầu chạy 2 lần tách phổi (ảnh và ảnh đảo, dùng chung với mô hình); chỉ khi xác suất lá phổi cao nhất ≥ 0,3 và chưa mất quá 15 giây mới thử xoay, mỗi hướng 1 lần tách phổi (không thử âm bản). Log `xray check: not a chest X-ray … PSPNet runs` ghi số lần chạy. Phổi nhỏ, lệch, một bên mờ/mất vẫn được chẩn đoán; phim xoay ngang được nhận kèm cảnh báo. Ngưỡng được đo trên 400 phim thật + 400 biến thể và 87 ảnh không phải X-quang: chặn 87/87, chặn nhầm 0/750 (bộ ảnh đo không đưa vào repo);
- `400 FILE_TOO_LARGE`.

Lỗi nạp mô hình:
- `503 MODEL_NOT_LOADED`: PG chưa nạp được;
- cũng trả `503 MODEL_NOT_LOADED` khi gửi ảnh mà phần xử lý ảnh chưa nạp được, ví dụ thiếu file BioViL-T.

Route đã bỏ trả `410 ENDPOINT_REMOVED`, để client cũ biết đường chuyển: `/predict`, `/predict/clinical`, `/predict/clinical-image` (các mô hình thử nghiệm trước, nay chỉ dùng `/predict/pg`), `/health/pg` và `/schema/pg` (nay là `/health` và `/schema`).

### Hướng dẫn cho phía web (form PG)

Web không gọi thẳng service này; mọi lời gọi qua backend Spring (`POST /api/predictions`). Phần dưới để giữ form khớp
với mô hình (`sillicosis-web/src/constants/clinicalFields.ts`).

1. **Không có tỉnh**: bản PG-noctx không dùng tỉnh; gửi `tinh` thì bị bỏ qua kèm cảnh báo (backend còn từ chối hẳn).
2. **Trường danh mục**:
   - Dùng ô chọn, giá trị gửi lên phải đúng **từng chuỗi** trong bảng mục 4 của [ml/pg/MO_TA_API.md](ml/pg/MO_TA_API.md), hoặc trong `levels` của `GET /schema`. Chuỗi phân biệt hoa thường, và giữ cả dấu ngoặc kép nếu bảng có.
   - Nhãn hiển thị có thể viết có dấu, ví dụ "Có" → gửi `Co`.
   - Cột kiểu `chu` (chỉ học được "có ghi / bỏ trống") và 4 cột nghề `cviec`, `pxuong`, `cviec1`, `cviec2` dùng ô chữ tự do.
   - Bỏ trống thì không gửi, hoặc gửi `null`/`""`.
3. **Không gửi** `bmi`, `fev1_fvc` và `*_lv`. Mô hình tự tính chúng từ `cao`/`can`, `fev1tt`/`fvctt` và chữ nghề.
4. **Kết quả**:
   - Hiện `xac_suat` dạng **phần trăm**, ví dụ `0.312` → "31%", so với `nguong` của nhóm (0,1627 có phim, 0,0631 không phim).
   - Nhãn theo `bao_nguy_co`: `true` → "Có nguy cơ", `false` → "Nguy cơ thấp". Không dùng "dương tính/âm tính".
   - Lượt có phim còn có `xac_suat_lam_sang` (so với `nguong_lam_sang`) và `xac_suat_anh` (thử nghiệm, không có ngưỡng).
   - Luôn kèm `disclaimer`, và hiện mọi câu trong `canh_bao`.
5. **`chu_y_vung`**: nếu hiển thị, ghi rõ nhãn **"tham khảo"** (mức chú ý của mô hình, không phải vị trí tổn thương). Tên vùng: `RU` phổi phải trên, `RM` phải giữa, `RL` phải dưới, `LU` trái trên, `LM` trái giữa, `LL` trái dưới.
6. **Ảnh**: là tuỳ chọn. Nếu gửi thì giữ bước xác nhận "Đây là phim X-quang ngực thẳng" như trước.

## Cài đặt & chạy

Chạy cả hệ thống bằng Docker thì xem [README gốc](../README.md); phần này chỉ cho chạy riêng service AI (dev).

```powershell
cd predict
python -m venv .venv
# Máy đã có sẵn torch thì dùng `python -m venv --system-site-packages .venv` để khỏi tải lại ~2.5 GB.
# requirements.txt ghim torch bản CUDA cu124; máy không có GPU vẫn chạy được (DEVICE=cpu) nhưng tải nặng hơn.
.\.venv\Scripts\python -m pip install -r requirements.txt
.\.venv\Scripts\python scripts\download_biovil.py     # tải BioViL-T (~105 MB), chỉ cần khi gửi ảnh
copy .env.example .env
.\.venv\Scripts\python -m uvicorn app.main:app --host 127.0.0.1 --port 8001
```

- Sau khi chạy, mở `http://127.0.0.1:8001/docs` để thử API.
- Khi chạy dev, service bind `127.0.0.1`; trong Docker nó chỉ nằm trong mạng nội bộ của compose. Service không bật CORS và không xác thực, vì chỉ backend Spring gọi tới nó, **không được mở ra Internet**.
- `MoHinhPG()` được nạp **một lần** lúc khởi động. Nếu nạp lỗi, service vẫn chạy nhưng `/schema` và `/predict/pg` trả 503.

## Riêng tư

- Service không lưu ảnh hay dữ liệu lâm sàng xuống đĩa.
- Log chỉ ghi tên endpoint, mã kết quả và thời gian xử lý. Log không ghi tên tệp, nội dung ảnh hay giá trị lâm sàng, vì ảnh có thể chứa tên hoặc ngày in trên phim.
- Thông báo lỗi 422 không lặp lại giá trị người dùng đã nhập.

## Test

```powershell
.\.venv\Scripts\python -m pytest -q
```

- Mọi test dùng dữ liệu giả và ảnh giả tạo bằng PIL, không dùng dữ liệu bệnh nhân thật.
- Test dùng trọng số PG có sẵn trong repo; test có ảnh cần thêm file BioViL-T (chạy `scripts/download_biovil.py` trước), thiếu thì tự `skip`.
