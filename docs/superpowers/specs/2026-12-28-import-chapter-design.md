# Spec: Import chapter từ file .md

Ngày: 2026-12-28 · Trạng thái: **đã duyệt 2026-12-28 (làm thẳng, không viết plan)**

Chỉ sửa frontend, không đổi API hay DB.

## Giao diện (`ChapterPage.tsx`)

- Menu `⋯` (Chapter actions) có mục **Import chapter** (icon `Upload`) ngay dưới **Export chapter**, ở mọi loại chương:
  đã Publish, truyện sáng tác, bản nháp khác.
- Bấm mở hộp chọn **một** file `.md`. Chọn lại đúng file đó vẫn được.
- Nội dung file thay toàn bộ ô Chapter text, không hỏi xác nhận. Toast `Imported <tên file>` có **Undo** trả lại đúng nội
  dung ô ngay trước khi áp dụng (kể cả phần chưa lưu).
- Chỉ đổi chữ trong ô: trạng thái thành Unsaved changes, người dùng tự bấm Save. Không đổi tiêu đề chương.
- Mục bị mờ khi chương đang bị khoá (đang dịch hoặc đang chạy một thao tác). Có chỉnh sửa chưa lưu thì vẫn bấm được.
- Nếu đọc file xong mà đã sang chương khác, chương đã bị khoá hoặc đang mở Sync from Wattpad thì không áp dụng.
- Undo bấm sau khi đã sang chương khác không ghi vào chương đó.

## Chuyển đổi nội dung (`lib/importChapter.ts`)

- Bỏ BOM đầu file; CRLF và CR đơn thành LF.
- `<u>…</u>` trong một dòng thành `__…__` (ngược với `ChapterExportFormat.markdown`).
- Giữ nguyên mọi thứ khác: dòng trống, `**đậm**`, `*nghiêng*`, `[center]`/`[right]`, dòng `# tiêu đề` đầu file.

## Lỗi (toast, ô chữ giữ nguyên)

Tên không phải `.md` (không phân biệt hoa thường), file trống, file không phải UTF-8 hợp lệ.

## Giới hạn đã biết

Export bỏ `[center]`/`[right]`, nên export rồi import lại sẽ mất căn lề (giữ nguyên, không sửa).
