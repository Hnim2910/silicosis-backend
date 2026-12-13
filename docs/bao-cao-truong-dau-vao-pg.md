# Thuộc tính lâm sàng đầu vào của model PG, đối chiếu với web

Cập nhật: 26/11/2026 (ảnh chụp lúc đối chiếu, trước bản PG-noctx).

> **Tình trạng 02/12/2026** (đọc trước bảng "Tổng hợp vấn đề" ở cuối):
> - `tinh`: mô hình hiện dùng là **PG-noctx**, không còn tỉnh; web đã bỏ ô tỉnh, backend từ chối cột này.
> - `n1`, `n2`, `n3`: web đã đổi thành ô "Ghi rõ … khác" của `tsho`, `tcdau`, `ytodau`.
> - `theluc`: web gửi số 1–5 (đủ giá trị 5); nhãn hiển thị chờ nhóm ML xác nhận.
> - `A9a`, `A9b`: không hỏi, web tự chép từ `tuoinghe`, `nampx`. `A12` vẫn ẩn (gửi trống) tới khi có câu hỏi gốc.
> - Còn mở: đơn vị của `slthuoc`, `tgdau`, `tgsut` (codebook chưa ghi), khoảng giá trị hợp lý của các ô số.

**Chuẩn so sánh là model.** Danh sách trường lấy theo nhóm biến của model PG (`PAG/scripts_v2/pag_lib.py` trong repo nghiên cứu mô hình, `cau_hinh_chung.json` bản xuất web). Danh sách dropdown là **mọi giá trị model đã học** (hợp của 5 fold, `fold*/ma_hoa_lam_sang.json`). Tên và ý nghĩa lấy từ `data/Dataset1_DTA_Codebook.xlsx`; chỗ có dấu *(suy luận)* là codebook chưa có và mình tự suy ra.

Web so sánh: `sillicosis-web/src/constants/clinicalFields.ts` (repo `sillicosis-web`, nhánh `main`).

**Cách đọc**
- Loại dữ liệu có 3 loại: **ô số**, **ô text**, **dropdown**.
- Dropdown ghi đúng chuỗi model nhận (không dấu, phân biệt hoa thường). Model coi giá trị ngoài danh sách là "không nhận ra".
- "Có ghi / trống" nghĩa là model chỉ học được trường có được điền hay không. Điền gì cũng như nhau.
- "Khớp" nghĩa là web có đủ ô, đúng loại, đúng giá trị. Khi web gộp các cách viết khác của cùng một nghĩa (ví dụ `VIEM DD` và `viem DD`) thì vẫn tính là khớp.

## 1. Nhân khẩu & thể trạng

| # | Trường | Tên đầy đủ | Ý nghĩa tổng quan | Loại | Giá trị ví dụ / dropdown | So với web |
|---|---|---|---|---|---|---|
| 1 | `gioitinh` | Giới tính | Giới tính người lao động | dropdown | `Nam`, `Nu` | Khớp (lấy từ tài khoản) |
| 2 | `namsinh` | Năm sinh | Năm sinh, dùng để tính tuổi | ô số | 1975, 1988, … | Khớp (lấy từ tài khoản) |
| 3 | `cao` | Chiều cao | Chiều cao (cm, codebook ghi "nhiều khả năng"), dùng để tính BMI | ô số | 158, 170, … | Khớp |
| 4 | `can` | Cân nặng | Cân nặng (kg, "nhiều khả năng"), dùng để tính BMI | ô số | 55, 68, … | Khớp |
| 5 | `A6` | Tình trạng hôn nhân *(suy luận từ nhãn giá trị)* | Câu A6 của phiếu khảo sát | dropdown | `Da ket hon va dang chung song`, `Chua ket hon`, `Li than`, `Li di`, `Goa` | Khớp |
| 6 | `hatd` | Huyết áp tâm thu | Huyết áp tối đa (mmHg, "nhiều khả năng") | ô số | 120, 135, … | Khớp |
| 7 | `hatt` | Huyết áp tâm trương | Huyết áp tối thiểu (mmHg, "nhiều khả năng") | ô số | 75, 85, … | Khớp |
| 8 | `mach` | Mạch | Nhịp tim (lần/phút, "nhiều khả năng") | ô số | 72, 80, … | Khớp |
| 9 | `theluc` | Phân loại thể lực | Xếp loại sức khỏe khi khám; mã 1–5, codebook chưa có nhãn | ô số | 1, 2, … (dữ liệu có 1–5) | **Sai định dạng + thiếu giá trị:** model nhận số, web làm dropdown chỉ có 1–4 (thiếu 5). Web còn tự đặt nhãn "Loại 1…4" chưa có căn cứ |

## 2. Phơi nhiễm / nghề

| # | Trường | Tên đầy đủ | Ý nghĩa tổng quan | Loại | Giá trị ví dụ / dropdown | So với web |
|---|---|---|---|---|---|---|
| 10 | `cviec` | Công việc hiện tại | Tên công việc. Model tự quy về 10 cấp nghề theo mức bụi (`cviec_lv`) | ô text | Công nhân nghiền đá, Thợ hàn, … | Khớp |
| 11 | `pxuong` | Phân xưởng / nơi làm việc | Tên phân xưởng, quy về cấp nghề (`pxuong_lv`) | ô text | Phân xưởng nghiền sàng, Lò nung, … | Khớp |
| 12 | `tuoinghe` | Tuổi nghề | Số năm làm nghề | ô số | 5, 12, … | Khớp |
| 13 | `nampx` | Số năm tại phân xưởng | Số năm làm ở phân xưởng / nơi làm việc hiện tại | ô số | 3, 10, … | Khớp |
| 14 | `cv5nam` | Thay đổi công việc trong 5 năm gần đây | Có đổi việc trong 5 năm qua không | dropdown | `Co`, `Khong` | Khớp (web ghi "Có làm công việc khác…", cùng nghĩa) |
| 15 | `cviec1` | Công việc trước đây 1 | Tên công việc trước, quy về cấp nghề | ô text | Thợ khoan đá, Phụ hồ, … | Khớp |
| 16 | `tgian1` | Thời gian làm công việc 1 | Số năm làm công việc trước đây 1 | ô số | 2, 5, … | Khớp |
| 17 | `cviec2` | Công việc trước đây 2 | Tên công việc trước nữa. Model chỉ học được "có ghi / trống" | ô text | Công nhân xây dựng, … | Khớp |
| 18 | `tgian2` | Thời gian làm công việc 2 | Số năm làm công việc trước đây 2 | ô số | 1, 4, … | Khớp |
| 19 | `A7` | Ngành sản xuất *(suy luận từ nhãn giá trị)* | Câu A7: ngành, cũng là loại bụi tiếp xúc | dropdown | `VLXD`, `Luyen kim`, `"Khai thac, che tac da"`, `Khai thac, che tac da`, `Khai thac da Granit`, `Khai thac/che bien quang`, `SX gom/su/thuy tinh`, `Khac` | Khớp (web gộp 2 cách viết của "Khai thác, chế tác đá") |
| 20 | `A9a` | Số năm làm nghề (A9a) *(suy luận: trùng `tuoinghe`)* | Câu A9a, codebook chưa có nội dung | ô số | 5, 12, … | **Thiếu ô.** Web không hỏi mà tự chép từ `tuoinghe` khi gửi |
| 21 | `A9b` | Số năm tại phân xưởng (A9b) *(suy luận: trùng `nampx`)* | Câu A9b, codebook chưa có nội dung | ô số | 3, 10, … | **Thiếu ô.** Web tự chép từ `nampx` |
| 22 | `A10` | Hình thức làm việc *(suy luận)* | Câu A10 | dropdown | `Hop dong toan thoi gian`, `Hop dong ban thoi gian`, `Vien chuc`, `Khac` | Khớp |
| 23 | `A11` | Loại hợp đồng lao động *(suy luận)* | Câu A11 | dropdown | `Hop dong dai han`, `Hop dong ngan han`, `Khong ky hop dong`, `Vien chuc`, `Khac` | Khớp |
| 24 | `A12` | Câu A12 *(chưa rõ nội dung)* | Câu hỏi Có/Không, codebook chưa có nội dung | dropdown | `Co`, `Khong` | **Thiếu ô.** Web ẩn và gửi trống, trong khi dữ liệu học không bao giờ trống |
| 25 | `F4mu` | Đội mũ bảo hộ *(suy luận)* | Mức độ dùng mũ bảo hộ khi làm việc | dropdown | `Rat thuong xuyen`, `Thuong xuyen`, `Thinh thoang`, `Hiem khi`, `Khong su dung` | Khớp |
| 26 | `F4ung` | Đi ủng bảo hộ *(suy luận)* | Mức độ đi ủng | dropdown | như `F4mu` (5 giá trị) | Khớp |
| 27 | `F4KhauTrang` | Đeo khẩu trang *(suy luận)* | Mức độ đeo khẩu trang | dropdown | như `F4mu` (5 giá trị) | Khớp |
| 28 | `F4gang` | Đeo găng tay *(suy luận)* | Mức độ đeo găng | dropdown | như `F4mu` (5 giá trị) | Khớp |
| 29 | `F4BHLD` | Mặc quần áo bảo hộ lao động *(suy luận)* | Mức độ mặc đồ bảo hộ | dropdown | `Rat thuong xuyen`, `Thuong xuyen`, `Thinh thoang`, `Khong su dung` (không có `Hiem khi`) | Khớp |
| 30 | `F4Kinh` | Đeo kính bảo hộ *(suy luận)* | Mức độ đeo kính | dropdown | như `F4mu` (5 giá trị) | Khớp |

## 3. Hút thuốc

| # | Trường | Tên đầy đủ | Ý nghĩa tổng quan | Loại | Giá trị ví dụ / dropdown | So với web |
|---|---|---|---|---|---|---|
| 31 | `hutthuoc` | Tình trạng hút thuốc | Có hút thuốc không | dropdown | `Co hut thuoc`, `Khong hut thuoc` | Khớp |
| 32 | `slthuoc` | Số lượng thuốc hút | Lượng thuốc hút; codebook ghi **cần xác nhận đơn vị** (dữ liệu 0,1–60) | ô số | 5, 10, … | **Sai định dạng nhẹ:** web không ghi đơn vị |

## 4. Triệu chứng & tiền sử

| # | Trường | Tên đầy đủ | Ý nghĩa tổng quan | Loại | Giá trị ví dụ / dropdown | So với web |
|---|---|---|---|---|---|---|
| 33 | `tiensuhh` | Tiền sử bệnh hô hấp | Đã từng mắc bệnh hô hấp chưa | dropdown | `Co`, `Khong` | Khớp |
| 34 | `benhhh` | Bệnh hô hấp đã mắc | Ghi rõ bệnh (khi `tiensuhh` = Có) | dropdown | `VIEM HONG`, `viem hong`, `VIEM MUI DI UNG`, `VIEM HONG MAN` | Khớp (web gộp 2 cách viết "viêm họng") |
| 35 | `tsnoi` | Tiền sử nội khoa | Bệnh nội khoa đã mắc | dropdown | `KHONG`, `THA`, `viem da day`, `VIEM DD`, `viem DD`, `DA DAY`, `viem hong man tinh` | Khớp (web gộp 3 cách viết "viêm dạ dày") |
| 36 | `tsngoai` | Tiền sử ngoại khoa | Phẫu thuật đã làm | dropdown | `KHONG`, `MO RT`, `mo ruot thua`, `mo de` | Khớp (web gộp 2 cách viết "mổ ruột thừa") |
| 37 | `ho` | Ho | Có ho không | dropdown | `Co`, `Khong` | Khớp |
| 38 | `tdho` | Thời điểm ho | Ho lúc nào (khi `ho` = Có) | dropdown | `Ban ngay`, `Ban dem`, `Ca ngay va dem` | Khớp |
| 39 | `tsho` | Tính chất / tần suất ho | Kiểu ho (khi `ho` = Có) | dropdown | `Tung con`, `Lien tuc`, `Khac` | Khớp |
| 40 | `n1` | Tính chất ho khác – ghi rõ *(suy luận)* | Ô ghi rõ khi `tsho` = Khác. Số dòng có giá trị (285) khớp đúng số người chọn Khác (285) | dropdown | `thinh thoang`, `THINH THOANG`, `thi thoang` | **Sai ngữ nghĩa:** web đặt "Ghi chú khác về ho" và hiện khi `ho` = Có. Đúng ra phải hiện khi `tsho` = `Khac` |
| 41 | `khacdom` | Khạc đờm | Có khạc đờm không | dropdown | `Co`, `Khong` | Khớp |
| 42 | `loaidom` | Loại đờm | Loại đờm (khi khạc đờm) | dropdown | `Dom nhay`, `Dom mu` | Khớp |
| 43 | `tdkhacdo` | Thời điểm khạc đờm | Khạc đờm lúc nào | dropdown | `Ban ngay`, `Ban dem`, `Ca ngay va dem` | Khớp |
| 44 | `khotho` | Khó thở | Có khó thở không | dropdown | `Co`, `Khong` | Khớp |
| 45 | `mdkhotho` | Mức độ khó thở | Mức độ (khi khó thở) | dropdown | `Kho tho tung con`, `Kho tho khi gang suc`, `Kho tho khi lam viec nhe`, `"Kho tho thuong xuyen, ca khi nghi ngoi"`, `Kho tho thuong xuyen, ca khi nghi ngoi` | Khớp (web gộp 2 cách viết của mức cuối) |
| 46 | `tdkhotho` | Thời điểm khó thở | Khó thở lúc nào | dropdown | `Ban ngay`, `Ban dem`, `Ca ngay va dem` | Khớp |
| 47 | `daunguc` | Đau ngực | Có đau ngực không | dropdown | `Co`, `Khong` | Khớp |
| 48 | `vitridau` | Vị trí đau ngực | Đau ở đâu | dropdown | `Nguc phai`, `Nguc trai`, `Hai ben nguc`, `Dau sau xuong uc` | Khớp |
| 49 | `daulan` | Đau lan | Đau có lan ra không | dropdown | `Co`, `Khong` | Khớp |
| 50 | `tcdau` | Tính chất đau | Kiểu đau | dropdown | `De ep`, `Xiet chat`, `Nhu dao dam`, `Khac` | Khớp |
| 51 | `n2` | Tính chất đau khác – ghi rõ *(suy luận)* | Ô ghi rõ khi `tcdau` = Khác (192 dòng = 192 người chọn Khác) | dropdown | `nhoi` | **Sai ngữ nghĩa:** web hiện khi `daunguc` = Có. Đúng ra phải hiện khi `tcdau` = `Khac` |
| 52 | `tgdau` | Thời gian đau | Đau kéo dài bao lâu; **chưa rõ đơn vị** (dữ liệu 0,1–60) | ô số | 2, 5, … | **Sai định dạng nhẹ:** web không ghi đơn vị |
| 53 | `ytodau` | Yếu tố xuất hiện đau | Đau xuất hiện khi nào | dropdown | `Khi gang suc`, `Khi nghi ngoi`, `Khac` | Khớp |
| 54 | `n3` | Yếu tố xuất hiện đau khác – ghi rõ *(suy luận)* | Ô ghi rõ khi `ytodau` = Khác (205 dòng ≈ 206 người chọn Khác) | dropdown | `TU NHIEN` | **Sai ngữ nghĩa:** web hiện khi `daunguc` = Có. Đúng ra phải hiện khi `ytodau` = `Khac` |
| 55 | `ytotang` | Yếu tố làm tăng đau | Điều gì làm đau tăng hoặc đỡ | dropdown | `met moi dau tang`, `nghi ngoi do dau`, `NGHI NGOI`, `khong` | Khớp |
| 56 | `chaymui` | Chảy mũi | Có chảy mũi không | dropdown | `Co`, `Khong` | Khớp |
| 57 | `khan` | Khàn tiếng | Có khàn tiếng không | dropdown | `Co`, `Khong` | Khớp |
| 58 | `khokhe` | Khò khè | Có khò khè không | dropdown | `Co`, `Khong` | Khớp |
| 59 | `dhkhac` | Dấu hiệu khác | Triệu chứng khác, ghi tự do. Model chỉ học được "có ghi / trống" | ô text | Đau họng, Sốt nhẹ, … | Khớp |
| 60 | `metmoi` | Mệt mỏi | Có mệt mỏi không | dropdown | `Co`, `Khong` | Khớp |
| 61 | `sutcan` | Sụt cân | Có sụt cân không | dropdown | `Co`, `Khong` | Khớp |
| 62 | `socansut` | Số cân sụt | Sụt bao nhiêu (codebook: **cần xác nhận đơn vị**, dữ liệu 0,5–11,1) | ô số | 2, 3,5, … | Khớp (web ghi kg; nên xác nhận) |
| 63 | `tgsut` | Thời gian sụt cân | Sụt trong bao lâu; **chưa rõ đơn vị** (dữ liệu 1–365) | ô số | 30, 60, … | **Sai định dạng nhẹ:** web không ghi đơn vị |
| 64 | `bnn` | Tiền sử / ghi nhận bệnh nghề nghiệp | Đã được ghi nhận mắc bệnh nghề nghiệp chưa | ô số | 0 (không), 1 (có) | Khớp về giá trị. Web làm dropdown Có/Không nhưng gửi đúng số 1/0 |

## 5. Hô hấp ký

| # | Trường | Tên đầy đủ | Ý nghĩa tổng quan | Loại | Giá trị ví dụ / dropdown | So với web |
|---|---|---|---|---|---|---|
| 65 | `fvctt` | FVC thực tế | Dung tích sống gắng sức đo được (lít) | ô số | 3,2, 4,1, … | Khớp |
| 66 | `fev1tt` | FEV1 thực tế | Thể tích thở ra trong giây đầu, đo được (lít) | ô số | 2,8, 3,5, … | Khớp |

## 6. Khám thực thể

Các trường "vùng 1–6" là khám phổi theo 6 vùng. Codebook ghi **cần phiếu gốc để biết vùng nào**.

| # | Trường | Tên đầy đủ | Ý nghĩa tổng quan | Loại | Giá trị ví dụ / dropdown | So với web |
|---|---|---|---|---|---|---|
| 67 | `longnguc` | Hình dạng lồng ngực | Lồng ngực cân đối hay không | dropdown | `Can doi` | Khớp |
| 68 | `khoangls` | Khoang liên sườn | Bình thường hay giãn rộng | dropdown | `Binh thuong`, `Gian rong` | Khớp |
| 69 | `rungthan` | Rung thanh | Kết quả sờ rung thanh | dropdown | `Binh thuong` | Khớp |
| 70–75 | `rungt1`…`rungt6` | Rung thanh tăng – vùng 1…6 | Rung thanh tăng ở từng vùng | dropdown | chỉ "có ghi / trống" | Khớp (web: `Co` = "Có ghi nhận") |
| 76–81 | `rungg1`…`rungg6` | Rung thanh giảm – vùng 1…6 | Rung thanh giảm ở từng vùng | dropdown | chỉ "có ghi / trống" | Khớp |
| 82 | `go` | Gõ phổi | Kết quả gõ | dropdown | `Binh thuong` | Khớp |
| 83–88 | `goduc1`…`goduc6` | Gõ đục – vùng 1…6 | Gõ đục ở từng vùng | dropdown | chỉ "có ghi / trống" | Khớp |
| 89 | `riraopn` | Rì rào phế nang | Kết quả nghe | dropdown | `Binh thuong`, `Giam` | Khớp |
| 90 | `ran` | Ran phổi | Nghe có ran không | dropdown | `Co`, `Khong` | Khớp |
| 91 | `ranam` | Ran ẩm | Có ran ẩm (khi `ran` = Có) | dropdown | `Co` | Khớp |
| 92 | `ranno` | Ran nổ | Có ran nổ | dropdown | `Khong` | Khớp |
| 93 | `ranrit` | Ran rít | Có ran rít | dropdown | `Khong` | Khớp |
| 94 | `ranngay` | Ran ngáy | Có ran ngáy | dropdown | `Khong` | Khớp |
| 95 | `vtam1` | Ran ẩm – vùng 1 | Vị trí ran ẩm | dropdown | `Khong` | Khớp |
| 96 | `vtam4` | Ran ẩm – vùng 4 | Vị trí ran ẩm | dropdown | `Khong` | Khớp |
| 97–100 | `vtam2`, `vtam3`, `vtam5`, `vtam6` | Ran ẩm – vùng 2, 3, 5, 6 | Vị trí ran ẩm | dropdown | chỉ "có ghi / trống" | Khớp |
| 101–106 | `vtno1`…`vtno6` | Ran nổ – vùng 1…6 | Vị trí ran nổ | dropdown | chỉ "có ghi / trống" | Khớp |
| 107–112 | `vtrit1`…`vtrit6` | Ran rít – vùng 1…6 | Vị trí ran rít | dropdown | chỉ "có ghi / trống" | Khớp |
| 113–118 | `vtngay1`…`vtngay6` | Ran ngáy – vùng 1…6 | Vị trí ran ngáy | dropdown | chỉ "có ghi / trống" | Khớp |

## 7. Bối cảnh

| # | Trường | Tên đầy đủ | Ý nghĩa tổng quan | Loại | Giá trị ví dụ / dropdown | So với web |
|---|---|---|---|---|---|---|
| 119 | `tinh` | Tỉnh thu thập dữ liệu | Nơi khám | dropdown | `Thai Nguyen`, `Hai Duong`, `Binh Dinh`, `Phu Yen`, `Dong Nai` | Khớp với model hiện tại. **Sẽ thừa** khi có model mới bỏ tỉnh (PG-noctx) |

**Model tự tính, không phải ô nhập:**
- `bmi`, tính từ `cao` và `can`;
- `fev1_fvc`, tính từ `fev1tt` và `fvctt`;
- `cviec_lv`, `pxuong_lv`, `cviec1_lv`, `cviec2_lv`, tính từ chữ ở 4 ô công việc.

Web không hỏi các trường này, đúng như model.

## Tổng hợp vấn đề so với web

| Loại vấn đề | Trường |
|---|---|
| Thiếu ô | `A9a`, `A9b` (web tự chép từ `tuoinghe` / `nampx`); `A12` (ẩn, gửi trống) |
| Thừa | Không có trường nào web hỏi mà model không dùng. `tinh` sẽ thừa khi có model mới |
| Sai ngữ nghĩa | `n1`, `n2`, `n3`: là ô "ghi rõ Khác" của `tsho`, `tcdau`, `ytodau`, nhưng web đặt tên "ghi chú" và hiện theo `ho` / `daunguc` |
| Sai định dạng | `theluc` (model nhận số, web làm dropdown); `slthuoc`, `tgdau`, `tgsut` (web thiếu đơn vị, codebook cũng chưa xác nhận) |
| Thiếu hoặc sai giá trị dropdown | `theluc` thiếu giá trị 5. Các dropdown khác có đủ mọi nghĩa model nhận |
