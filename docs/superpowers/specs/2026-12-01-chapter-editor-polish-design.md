# Spec: Chapter editor polish (dropdown cuộn, số dòng, thanh Review tràn, giữ định dạng Wattpad)

Ngày: 2026-12-01 · Trạng thái: **chờ user duyệt**

## 1. Dropdown không hiện thanh cuộn

**Hiện trạng.** Mọi dropdown dùng `components/ui/Select.tsx` (Radix Select). Radix tự chèn CSS ẩn thanh cuộn của
`[data-radix-select-viewport]` và mong dùng `Select.ScrollUpButton` / `ScrollDownButton` thay thế, nhưng component
không gắn hai nút này. Danh sách dài hơn `max-height: min(320px, …)` (vd Novels › Details › Profile) bị khuất mà không
có dấu hiệu.

**Thay đổi.**
- `.select__viewport` hiện lại thanh cuộn mảnh (`scrollbar-width: thin` + `::-webkit-scrollbar` hiển thị lại, ghi đè
  CSS Radix bằng selector đủ mạnh).
- Thêm `RadixSelect.ScrollUpButton` / `ScrollDownButton` (icon `ChevronUp` / `ChevronDown` của lucide, cao 24px, chỉ
  hiện khi còn phần bị khuất, đúng hành vi Radix).
- Áp cho **mọi dropdown** (component dùng chung). Kiểu `frame` dùng màu `--on-frame`.

**Test.** `Select.test.tsx`: danh sách dài render được 2 nút cuộn; CSS test (qua `src/test/css.ts`) kiểm
`.select__viewport` không còn `scrollbar-width: none`.

## 2. Số dòng cho Chapter text

**Thay đổi.** Ô `Chapter text` (`ChapterTextEditor.tsx`) có **cột số dòng bên trái** kiểu trình soạn code.
- Đánh số theo **dòng thật** (tách bằng `\n`, bắt đầu từ 1, **dòng trống cũng được đếm**), khớp cột "Dòng" trong
  file review (story-reviewer / `story_scan.py` đếm `text.split("\n")` từ 1).
- Một dòng dài bị xuống dòng trong khung thì số chỉ hiện ở hàng hiển thị đầu tiên của dòng đó.
- Canh hàng bằng cùng kỹ thuật lớp mirror như `FindHighlights` (cùng font, line-height, padding, độ rộng; đo top của
  từng dòng), cập nhật khi gõ, khi đổi cỡ khung (ResizeObserver).
- Cột số chỉ để xem: không chọn/copy được (`user-select: none`, `aria-hidden`), nút Copy vẫn chỉ copy chữ.
- Màu `--ink-muted`, chữ nhỏ hơn chữ thân một bậc; dòng chứa con trỏ tô số bằng `--brand-2-ink`.
- Hiện trên mọi khổ màn hình; điện thoại cột hẹp hơn (đủ 3 chữ số).
- Chỉ áp cho ô Chapter text (không áp cột Original khi "Show original").

**Test.** Hàm thuần tính danh sách số dòng từ text (vd `"a\n\nb"` → 1,2,3); component render đúng số cột; cột
`aria-hidden`.

## 3. Thanh công cụ chương làm trang tràn ngang khi bật Review

**Nguyên nhân gốc (đã đo trên app thật, 1905px).** Trên desktop `.chapter-bar` là `flex-wrap: nowrap`
(`ChapterBar.css`, `@media (min-width: 761px)`). Bật Review thêm `Review · N` + `‹ ›`, max-content của thanh ≈ 911px >
cột 760px của `.page--narrow`. `.page` là grid cột `auto` nên cột nở theo (760 → 911px), mọi khối trong trang phình theo,
tràn khỏi `main` (840px) → thanh cuộn ngang, bố cục lệch. Không liên quan thao tác Apply.

**Thay đổi.**
- `.chapter-bar` trên desktop được **xuống hàng khi không đủ chỗ** (`flex-wrap: wrap`); khi đủ chỗ vẫn 1 hàng như
  cũ. Nhóm bên phải (`__actions`) xuống nguyên khối, giữ canh phải.
- Phòng hộ chung: `.page { grid-template-columns: minmax(0, 1fr); }` để không phần tử con nào đẩy cột trang rộng ra nữa
  (áp mọi trang; kiểm tra lại các trang `page--wide`).

**Test.** CSS test: `.page` có `grid-template-columns: minmax(0, 1fr)`; `.chapter-bar` trong media desktop không còn
`nowrap`. Chụp màn hình Edge CDP trang chương 1905px và 1280px khi bật Review: `scrollWidth === clientWidth`.

## 4. Giữ in đậm / in nghiêng / gạch chân / căn lề khi lấy chương từ Wattpad

**Hiện trạng.** `WattpadText.convert` bỏ mọi thẻ HTML (test hiện có còn khẳng định `<b>bold</b>` → `bold`). Chapter
text đã có cú pháp `**đậm**`, `*nghiêng*`, `__gạch chân__`, dòng bắt đầu `[center]` / `[right]` (`ChapterMarkup`
Java, `chapterMarkup.ts`), renderer ảnh chương đã vẽ theo cú pháp này.

**Thay đổi trong `WattpadText` (cả `parse` và `toPlain`, nên áp cho mọi đường: import, Fetch & translate, Sync
Originals, Reload original).**
- `<b>`, `<strong>` → `**…**`; `<i>`, `<em>` → `*…*`; `<u>` → `__…__`. Lồng nhau thì giữ cả hai theo cách
  `ChapterMarkup` đọc được (vd đậm + nghiêng = `***…***`); tổ hợp nào `ChapterMarkup` không đọc được thì giữ dấu ngoài
  cùng.
- Khoảng trắng đầu/cuối trong thẻ được đẩy ra ngoài dấu (`<b>chữ </b>` → `**chữ** `); thẻ rỗng / chỉ khoảng trắng
  thì bỏ; thẻ cắt ngang `<br>` thì đóng/mở lại dấu trên từng dòng.
- Đoạn có `style="text-align: center|right"` (hoặc `align=`) → mỗi dòng của đoạn bắt đầu bằng `[center] ` /
  `[right] `. Căn trái/justify thì không thêm gì.
- Dòng ngắt cảnh (`SceneBreak`) và placeholder ảnh giữ nguyên như cũ, không bọc dấu.
- Chấp nhận: dấu `*` / `_` có sẵn trong chữ gốc có thể bị hiểu là định dạng (hiếm).

**Dịch Gemini.** `TextChapterPrompt` thêm luật: giữ nguyên các dấu `**`, `*`, `__`, `[center]`, `[right]` quanh phần
dịch tương ứng, không thêm dấu mới.

**Chương đã lấy trước đây.** Không đổi tự động. Sync vẫn so ngày sửa trên Wattpad với `sourceFetchedAt` (không so
nội dung), nên đổi bộ chuyển **không** làm Sync báo "đã thay đổi" hàng loạt. Muốn có định dạng cho chương cũ thì lấy
lại chương đó bằng chức năng có sẵn (Reload original / Fetch lại).

**Test.** `WattpadTextTest`: sửa test cũ (giờ ra `**bold**` / `*soft*`), thêm ca lồng nhau, khoảng trắng trong thẻ,
thẻ rỗng, `<br>` trong thẻ, căn giữa/phải, ngắt cảnh không bị bọc. `TextChapterPrompt` test có câu luật mới.

## Ngoài phạm vi
- Ép lấy lại hàng loạt chương cũ để có định dạng.
- Số dòng cho cột Original / trang chương chụp ảnh.
- Đổi màu chủ đạo (giữ cam `#F39A42` / tím `#D9A1D9`).
