# Spec: Export .md chỉ còn nội dung, và lưu cặp Find / Replace with

Ngày: 2026-12-26 · Trạng thái: **đã duyệt 2026-12-26** (làm thẳng, không viết plan)

## 1. File `.md` khi export

**Hiện trạng.** `ChapterExportFormat.markdown` ghi `# <tiêu đề>` + một dòng trống trước nội dung, và giữ nguyên các dòng
trống ở cuối chương.

**Thay đổi.**
- Bỏ dòng `# <tiêu đề>` và dòng trống theo sau. File bắt đầu ngay bằng dòng đầu tiên của chương.
- Bỏ mọi dòng trống / khoảng trắng ở cuối; file kết thúc ngay sau ký tự cuối cùng, không có `\n`.
- Áp cho cả export cả truyện và export từng chương (dùng chung một hàm).
- Giữ nguyên: tên file (`007 - Chương 7 - ….md`, vẫn có tiêu đề), file `.html`, dòng trống ở đầu và giữa chương.

**Ảnh hưởng ngoài app.**
- Số dòng trong file `.md` khớp số dòng ở ô Chapter text (trước đây lệch 2 dòng).
- `story_scan.py` và `apply_fixes.py` không cần dòng `#`, chạy bình thường.
- Agent `story-reviewer` nhận chương 18+ qua vài dấu hiệu, một trong số đó là `[18+]` ở dòng đầu file. Nếu `[18+]` chỉ
  nằm trong tiêu đề chương thì sau thay đổi này dấu đó chỉ còn ở tên file.

**Test.** `ChapterExportFormatTest`: không có heading; cắt dòng trống cuối (`\n`, `\r\n`, dòng chỉ có dấu cách); giữ
dòng trống ở giữa.

## 2. Lưu cặp Find / Replace with

### Giao diện (`FindReplace.tsx`)

Hàng nút: `[ ] Match case` · `[ ] Save` · `1 of 5` · `‹ ›` · **[Saved]** · `Replace` · `Replace all`

- **Checkbox `Save`**, mặc định tắt. Đang bật mà bấm `Replace` hoặc `Replace all` và chữ thực sự được thay thì lưu cặp
  đang nhập, kèm trạng thái Match case. (Lần bấm `Replace` đầu tiên chỉ chọn chỗ khớp thì chưa lưu.)
  - Cặp đã có sẵn: không tạo bản trùng, không báo lỗi.
  - Lưu lỗi: chữ vẫn được thay, hiện toast lỗi.
- **Nút Saved** (icon, nhãn `Saved replacements`) ngay trước `Replace`, mở popover danh sách, mới nhất ở trên.
  - Mỗi dòng: `tìm → thay`; cặp có Match case thêm nhãn `Aa`; "thay" rỗng hiện `(delete)`.
  - **Bấm một dòng: thay tất cả ngay** trong chương theo cặp đó, đóng popover, toast `Replaced N` có `Undo` như
    Replace all hiện tại. Không khớp chỗ nào: toast `No matches`, chữ không đổi.
  - Không đụng tới hai ô Find / Replace with đang nhập.
  - Nút xoá ở cuối mỗi dòng chỉ là icon (`IconButton`, không có chữ, có `aria-label`), xoá cặp khỏi danh sách (không ảnh hưởng chữ đã thay).
  - Danh sách trống: `No saved replacements yet.`
  - Nút luôn bấm được, kể cả khi ô Find đang trống.
- Thay chữ chỉ đổi nội dung trong ô soạn; vẫn phải bấm Save của chương để lưu chương, như hiện tại.

### Phạm vi

Danh sách **dùng chung cho mọi truyện**.

### Database (Flyway `V32__saved_replacement.sql`)

`t_saved_replacement`:

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | identity, PK | |
| `find_text` | `VARCHAR2(500 CHAR)` NOT NULL | giữ nguyên khoảng trắng, không trim |
| `replace_text` | `VARCHAR2(500 CHAR)` NULL | Oracle coi chuỗi rỗng là NULL; API trả `""` |
| `match_case` | cờ 0/1 NOT NULL | |
| `created_at` | `TIMESTAMP(6) WITH TIME ZONE` NOT NULL | |

Unique (`find_text`, `replace_text`, `match_case`). Cùng "tìm" nhưng khác "thay" là hai cặp riêng.

### API (chỉ admin)

- `GET /api/saved-replacements` → `[{id, find, replace, matchCase}]`, mới nhất trước.
- `POST /api/saved-replacements` `{find, replace, matchCase}` → cặp đã lưu; đã có thì trả cặp cũ. `find` rỗng hoặc
  ô nào quá 500 ký tự → 400.
- `DELETE /api/saved-replacements/{id}` → 204, kể cả khi cặp không còn.

### Test

- Backend: lưu, lưu trùng, `replace` rỗng, giữ khoảng trắng, validate, xoá, thứ tự.
- Frontend: Save tắt thì không gọi API; Save bật + Replace / Replace all thì lưu đúng cặp; bấm cặp đã lưu thay hết và
  Undo được; không khớp; xoá; danh sách trống; lỗi lưu không chặn việc thay chữ.
- Chụp màn hình desktop và điện thoại để kiểm tra hàng nút không tràn.

## Ngoài phạm vi

Sửa cặp đã lưu, tìm kiếm trong danh sách, chạy nhiều cặp cùng lúc, regex, danh sách riêng theo truyện.
