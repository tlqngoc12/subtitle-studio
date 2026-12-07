# Subtitle Studio

Dán link YouTube, nhận về phụ đề tiếng Anh đã làm sạch dưới dạng file `.srt` để dịch tay sang tiếng Việt.

- Ưu tiên phụ đề do người đăng tải lên (manual); không có thì dùng phụ đề tự động (auto-generated).
- Với phụ đề tự động, khử kiểu hiển thị "cuộn" của YouTube (mỗi câu bị lặp 2–3 lần) và gộp các đoạn ngắn thành câu trọn ý.
- Lưu lại các video đã lấy; lấy lại cùng video thì trả về ngay, không gọi YouTube lần nữa.
- File `.srt` dùng UTF-8, CRLF, có tuỳ chọn BOM cho player cũ.
- Muốn thay phụ đề tiếng Anh bằng file tốt hơn: ở khung kết quả bấm **Replace English subtitles**, chọn file `.srt` hoặc `.vtt` (tối đa 5 MB). App thay toàn bộ dòng Engsub trong database và ghi lại `<id>.en.srt`; Vietsub do Gemini dịch, bản dịch dở (`translate-partial`) và `<id>.vi_auto.srt` bị xoá vì dịch từ Engsub cũ, rồi bấm Translate để dịch lại. Vietsub tự upload (`vi_manual`) có timing riêng nên được giữ nguyên. Không dùng được khi video đang được dịch.

Và xem video với Vietsub:

- Menu **Vietsub** (`/vietsub`): dán link YouTube và chọn file `.srt` tiếng Việt bạn đã dịch (giữ nguyên timing) → app lưu Vietsub. Bên dưới là danh sách quản lý với các nút Download / Replace / Delete Vietsub.
- Menu **Vietsub** › tab **Playlists** (`/vietsub/playlists`): tạo playlist cho các video đã có Vietsub, đổi tên, xoá; mở một playlist để kéo thả (hoặc ↑ ↓) sắp thứ tự và gỡ video. Thêm video bằng nút **Save to playlist** ở từng dòng Manage Vietsub (tick để thêm vào cuối, bỏ tick để gỡ, "New playlist" để tạo mới).
- Menu **Vietsub list** (`/vietsub/list`): chọn video để xem trên YouTube kèm Vietsub. Ô **Search** lọc theo tên video và kênh (không phân biệt hoa thường và dấu: "cho dem" tìm được "Chợ Đêm"); các chip **All** / từng playlist ở trên danh sách. Chọn playlist thì có khung kiểu YouTube (ảnh bìa, **Play all**) và video đánh số theo thứ tự. Nút ⛶ ở góc dưới bên phải (hoặc phím `F`) bật/tắt toàn màn hình mà Vietsub vẫn hiện; phụ đề có sẵn của YouTube được tắt.
- Xem từ playlist (`/vietsub/{id}?playlist={playlistId}`): khung playlist bên cạnh player với **Previous / Next** (`Shift+P` / `Shift+N`) và công tắc **Autoplay** (mặc định bật, trình duyệt nhớ lựa chọn): hết video thì tự sang video kế tiếp, kể cả khi đang toàn màn hình; hết video cuối thì dừng.
- Menu **Profile** (`/profiles`): trang giới thiệu EmiBonnie, Emi và Bonnie. Bấm **Edit** để thêm, sửa, xoá, sắp xếp các khối: Text (Markdown), Image, Gallery, Music / Video (link YouTube hoặc Spotify), Links, Quick facts. Ảnh upload (JPEG/PNG/WebP/GIF, tối đa 10 MB) lưu ở `./data/media/`.

Kế hoạch các phase sau (sửa trực tiếp, chế độ kiểm tra song ngữ, engine dịch) nằm trong [PLAN.md](PLAN.md).

## Chạy bằng Docker (khuyến nghị)

Cần Docker (Docker Desktop trên Windows/macOS). Compose chạy 2 container: **Oracle Database Free** và app.

```bash
cp .env.example .env          # rồi đặt mật khẩu của bạn trong .env (file này không được commit)
docker compose up -d --build  # lần đầu tải image Oracle (vài GB)
docker compose ps             # chờ cả hai báo (healthy)
```

Mở http://localhost:8080. Thiếu `.env` thì compose dừng và báo biến nào còn thiếu. Cổng 8080 chỉ mở cho chính máy này (`127.0.0.1`), không truy cập được từ thiết bị khác trong mạng LAN; container bị giới hạn 2 GB RAM và `HEALTHCHECK` gọi `/api/ping`.

- **Database:** Oracle, dữ liệu trong volume Docker `subtitle-studio_oracle-data`. Schema do Flyway tạo (`src/main/resources/db/migration`).
- **`./data`:** chứa phụ đề (`subs/`: `.vtt`, `en.srt`, `vi_auto.srt`, `vi_manual.srt`), hồ sơ dịch Gemini (`prompts/`) và ảnh của trang Profile (`media/`). Trên Linux, thư mục này phải cho uid 10001 ghi được: `sudo chown -R 10001 data`.
- Image app có sẵn JRE 21, yt-dlp và deno (JS runtime mà yt-dlp cần để xử lý YouTube).
- `docker build` **không chạy test** (`-DskipTests`, có cache Maven/npm nên build lại nhanh). Chạy `mvn test` và `cd frontend && npm test` trước khi commit.

### Xem dữ liệu bằng SQL Developer / DBeaver

| | |
|---|---|
| Host / cổng | `localhost` / `1521` (chỉ mở cho máy này) |
| Service name | `FREEPDB1` |
| User / mật khẩu | `subtitle_studio` / giá trị `SUBTITLESTUDIO_DB_PASSWORD` trong `.env` |

Lưu ý:

- Oracle phải đang chạy (`docker compose ps` báo `healthy`) thì mới kết nối được.
- Cổng 1521 chỉ mở trên máy này, máy khác trong mạng không vào được.
- Bạn sẽ thấy 4 bảng: `VIDEO`, `CUE` (Engsub), `VI_CUE` (Vietsub) và `flyway_schema_history` (lịch sử migration).
- **DBeaver:** New Connection → Oracle → chọn **Service Name** → điền như bảng trên. Lần đầu DBeaver sẽ hỏi tải driver, bấm Download.
- **SQL Developer:** New Connection → Connection Type **Basic** → chọn **Service name** → điền như bảng trên → Test → Connect.
- Nên tránh sửa hay xoá dữ liệu trực tiếp bằng công cụ SQL khi app đang chạy. Nếu muốn thay đổi schema thì thêm file migration `V2__...sql`.

### Sao lưu và khôi phục

Sao lưu nguội (dừng hẳn để file dữ liệu nhất quán):

```bash
docker compose down
docker run --rm -v subtitle-studio_oracle-data:/src -v D:/backup:/backup alpine tar czf /backup/oracle-data-2026-11-03.tgz -C /src .
docker compose up -d
```

Ảnh của trang Profile nằm ở `./data/media/` (tên file là cột `storage_key` trong bảng `t_media`), không nằm trong volume Oracle: sao lưu thư mục này cùng lúc với volume.

Khôi phục vào volume rỗng: `docker compose down`, `docker volume rm subtitle-studio_oracle-data`, rồi
`docker run --rm -v subtitle-studio_oracle-data:/dst -v D:/backup:/backup alpine tar xzf /backup/oracle-data-2026-11-03.tgz -C /dst`, rồi `docker compose up -d`.

Tham khảo (xuất logic bằng Data Pump, công cụ DBA Oracle hay dùng):

```bash
docker compose exec oracle expdp subtitle_studio/<mật khẩu>@FREEPDB1 schemas=subtitle_studio directory=DATA_PUMP_DIR dumpfile=ss.dmp
```

Quên mật khẩu SYS: `docker compose exec oracle resetPassword <mật khẩu mới>`.

## Chạy trực tiếp trên máy

Cần:

- JDK 21
- [yt-dlp](https://github.com/yt-dlp/yt-dlp) trong `PATH`, kèm [deno](https://deno.com)
  - Windows: `winget install yt-dlp.yt-dlp DenoLand.Deno`
  - macOS: `brew install yt-dlp deno`
- Maven 3.9+ (không cần cài Node: Maven tự tải Node để build frontend)

```bash
mvn package
java -jar target/subtitle-studio-0.1.0-SNAPSHOT.jar
```

Mở http://localhost:8080. Mặc định dùng **H2** (DB dev `./data/dev.mv.db`, chạy cùng migration Oracle ở `MODE=Oracle`). Muốn chạy với Oracle (ví dụ Oracle trong compose): đặt `SPRING_PROFILES_ACTIVE=oracle`, `SUBTITLESTUDIO_DB_USER=subtitle_studio`, `SUBTITLESTUDIO_DB_PASSWORD=...` (và `SUBTITLESTUDIO_DB_HOST` nếu không phải `localhost`).

## Cấu hình

| Thuộc tính | Biến môi trường | Mặc định | Ý nghĩa |
|---|---|---|---|
| `subtitle-studio.data-dir` | `SUBTITLESTUDIO_DATADIR` | `./data` | Thư mục chứa `subs/*.vtt` (và DB H2 dev) |
| `subtitle-studio.allowed-hosts` | `SUBTITLESTUDIO_ALLOWED_HOSTS` | (trống) | Tên host phụ được vào admin, cách nhau bằng dấu phẩy (vd tên Tailscale `*.ts.net`); không wildcard, không port |
| `spring.profiles.active` | `SPRING_PROFILES_ACTIVE` | (trống = H2) | `oracle` để dùng Oracle |
| | `SUBTITLESTUDIO_DB_HOST` / `_USER` / `_PASSWORD` | `localhost` / bắt buộc / bắt buộc | Kết nối Oracle (profile `oracle`) |
| `subtitle-studio.ytdlp.path` | `SUBTITLESTUDIO_YTDLP_PATH` | `yt-dlp` | Đường dẫn tới yt-dlp |
| `subtitle-studio.ytdlp.timeout` | `SUBTITLESTUDIO_YTDLP_TIMEOUT` | `60s` | Quá thời gian thì dừng yt-dlp |
| `server.port` | `SERVER_PORT` | `8080` | Cổng HTTP |
| `logging.file.name` | `LOGGING_FILE_NAME` | `{data-dir}/logs/app.log` | File log (để trống = chỉ ghi ra console) |
| `subtitle-studio.gemini.api-key` | `GEMINI_API_KEY` | (trống = tắt) | Key Gemini để dịch Vietsub tự động |
| `subtitle-studio.gemini.model` | `SUBTITLESTUDIO_GEMINI_MODEL` | `gemini-3.6-flash` | Model Gemini (nên dùng bản Flash có free tier) |
| `subtitle-studio.gemini.fallback-models` | `SUBTITLESTUDIO_GEMINI_FALLBACKMODELS` | `gemini-3.5-flash-lite`, `gemini-3.1-flash-lite`, `gemini-3.8-flash` | Thử lần lượt khi model trước quá tải (HTTP 503) hoặc hết quota free (HTTP 429, quota tính riêng từng model, khoảng 20 request/ngày); không thử lại cùng model |
| `subtitle-studio.backup.cron` | `SUBTITLESTUDIO_BACKUP_CRON` | `0 0 12 * * *` | Lịch sao lưu hằng ngày của app (cron Spring, giây trước, múi giờ `Asia/Ho_Chi_Minh`); để trống = không chạy hằng ngày (nút Backup now vẫn dùng được) |
| `subtitle-studio.gemini.timeout` | `SUBTITLESTUDIO_GEMINI_TIMEOUT` | `3m` | Quá thời gian thì báo lỗi |
| `subtitle-studio.gemini.max-duration` | `SUBTITLESTUDIO_GEMINI_MAXDURATION` | `180m` | Video dài hơn không dịch tự động |
| `subtitle-studio.gemini.part-duration` | `SUBTITLESTUDIO_GEMINI_PARTDURATION` | `45m` | Video tới độ dài này dịch bằng một request; dài hơn thì chia theo ranh giới câu thành các đoạn tối đa bằng này (và tối đa 400 câu mỗi đoạn), dịch lần lượt |
| `subtitle-studio.publish.cloudflare-api-token` | `CLOUDFLARE_API_TOKEN` | (trống = tắt Publish) | API token Cloudflare (quyền Cloudflare Pages: Edit) |
| `subtitle-studio.publish.cloudflare-account-id` | `CLOUDFLARE_ACCOUNT_ID` | (trống) | Account ID Cloudflare |
| `subtitle-studio.publish.cloudflare-d1-database-id` | `CLOUDFLARE_D1_DATABASE_ID` | (trống = tắt đếm lượt đọc) | ID database D1 `novel-reads`; có thì Publish kèm Pages Functions đếm lượt đọc truyện |
| `subtitle-studio.publish.r2-bucket` / `r2-access-key-id` / `r2-secret-access-key` | `SUBTITLESTUDIO_PUBLISH_R2_BUCKET` / `_R2_ACCESS_KEY_ID` / `_R2_SECRET_ACCESS_KEY` | (trống = ảnh chương vẫn nằm trong deploy Pages) | Cả 3 có giá trị thì ảnh chương lưu ở bucket R2 và phục vụ qua Pages Function; xem mục *Ảnh chương trên R2* |
| `subtitle-studio.publish.project` | `SUBTITLESTUDIO_PUBLISH_PROJECT` | (trống) | Tên project Cloudflare Pages; trang public ở `https://<project>.pages.dev` |
| `subtitle-studio.publish.indexable` | `SUBTITLESTUDIO_PUBLISH_INDEXABLE` | `false` | `false` = noindex (Google không đưa trang lên kết quả tìm kiếm) |
| `subtitle-studio.publish.site-url` | `SUBTITLESTUDIO_PUBLISH_SITE_URL` | (trống = `https://<project>.pages.dev`) | Gốc URL cho canonical, Open Graph và sitemap; dùng tên miền riêng thì điền vào, không có `/` cuối |
| `subtitle-studio.publish.google-verification` | `SUBTITLESTUDIO_PUBLISH_GOOGLE_VERIFICATION` | (trống) | Mã xác minh Google Search Console (thẻ HTML); có thì chèn `<meta name="google-site-verification">` vào mọi trang |
| `subtitle-studio.publish.wrangler-path` | `SUBTITLESTUDIO_PUBLISH_WRANGLER_PATH` | `wrangler` (image Docker: `/opt/wrangler/...`) | CLI deploy của Cloudflare |
| `subtitle-studio.publish.timeout` | | `5m` | Quá thời gian thì Publish báo lỗi |

## Dùng admin trên điện thoại (Tailscale)

1. Cài Tailscale trên PC và điện thoại, cùng một tài khoản.
2. Trên PC chạy một lần: `tailscale serve --bg 8080` (proxy `https://<máy>.<tailnet>.ts.net` về `http://127.0.0.1:8080`).
3. Đặt tên host đó (không có `https://`) vào `SUBTITLESTUDIO_ALLOWED_HOSTS` trong `.env`, rồi khởi động lại app.
4. Mở `https://<máy>.<tailnet>.ts.net` trên điện thoại.

Giữ cổng 8080 chỉ bind `127.0.0.1`; không mở ra LAN. Host lạ vẫn bị chặn (403 `FORBIDDEN_ORIGIN`).

## Trang public cho nhóm fan (Publish)

Nút **Publish** (góc phải thanh đầu trang) xuất bản **chỉ đọc** lên Cloudflare Pages (miễn phí, chạy 24/24, máy bạn tắt vẫn xem được): **Vietsub list** (tìm kiếm, playlist), trang **xem video kèm Vietsub** (chế độ playlist, Autoplay) và **Profile**. Khách không đăng nhập, không sửa được gì; không có Engsub, file `.srt`, hồ sơ dịch hay trạng thái dịch. Khách chỉ thấy thay đổi **sau khi bạn bấm Publish** lần nữa.

**Lần đầu (khoảng 10 phút):**
1. Tạo tài khoản [Cloudflare](https://dash.cloudflare.com) (miễn phí). Sao lưu dữ liệu trước (mục *Sao lưu và khôi phục*).
2. Tạo project Pages trống. Cách chắc chắn nhất (sau khi đã có token ở bước 3–5): `docker compose run --rm --no-deps --entrypoint /opt/wrangler/node_modules/.bin/wrangler subtitle-studio pages project create <tên> --production-branch main`. Hoặc trong dashboard: **Workers & Pages** (có thể nằm dưới **Compute**) → **Create** → **Pages** → **Direct Upload**. Dòng "available at …" cho biết link thật: nếu tên `*.pages.dev` đã có người dùng, Cloudflare thêm hậu tố (vd `-bkx`) — khi đó nên chọn tên khác để link khớp tên project.
3. **My Profile → API Tokens → Create Token → Custom token** (loại **User API Token**): quyền **Account → Cloudflare Pages → Edit**, chỉ cho account của bạn. Copy token (chỉ hiện một lần).
4. Account ID: trang **Workers & Pages** (cột bên phải) hoặc URL dashboard.
5. Điền vào `.env`: `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`, `SUBTITLESTUDIO_PUBLISH_PROJECT` (tên project ở bước 2); `docker compose up -d`.
6. Bấm **Publish** → xác nhận → chờ thông báo **Published** → **Open site**. Gửi link `https://<project>.pages.dev` cho nhóm.

- **Ảnh chương trên R2 (tuỳ chọn):** Pages Free giới hạn 20.000 file mỗi deploy, nên ảnh chương (`/novel-images/*`) có thể để ở Cloudflare R2. Khi cả 3 biến R2 có giá trị, Publish upload ảnh còn thiếu lên bucket **trước** khi deploy, và chỉ dọn ảnh thừa **sau** khi deploy thành công; người đọc vẫn thấy cùng URL. Việc bạn tự làm trên Cloudflare:
  1. Dashboard → R2 → bật R2 (khai báo thẻ; trong hạn mức free thì không mất phí).
  2. Tạo bucket, ví dụ `subtitle-studio-novel-images`, location tự động.
  3. R2 → Manage API tokens → tạo token **Object Read & Write**, chỉ cho bucket này. Chép Access Key ID và Secret vào `.env` cùng tên bucket.
  4. API token cho wrangler (`CLOUDFLARE_API_TOKEN`) có thể cần thêm quyền R2 để `wrangler pages deploy` gắn binding; deploy báo thiếu quyền thì thêm quyền R2 cho token đó.
  5. Restart app và bấm Publish. Lần đầu lâu vì phải upload khoảng 12.700 ảnh (nút Publish hiện tiến độ).
  6. **Rollback:** nếu quay về một bản deploy cũ trong dashboard Pages, ảnh mà chỉ bản cũ dùng có thể đã bị xoá khỏi R2. Muốn quay lại an toàn thì sửa trong app rồi Publish lại.
  7. Theo dõi số request Functions mỗi ngày ở dashboard (Workers & Pages → project → Metrics).

  | Dịch vụ | Hạn mức Free | Hiện tại / ước tính |
  |---|---|---|
  | R2 lưu trữ | 10 GB | 1,6 GB |
  | R2 Class A (put, list, delete) | 1 triệu thao tác/tháng | Lần đầu khoảng 12.700, sau đó vài trăm mỗi lần Publish |
  | R2 Class B (get, head) | 10 triệu thao tác/tháng | Mỗi lượt xem một ảnh là 1 thao tác |
  | Pages Functions | 100.000 request/ngày, tính chung với `/api/reads` | Mỗi ảnh là 1 request; trình duyệt cache 1 năm nên đọc lại không tốn |

  **Khi hết 100.000 request Functions trong ngày,** Function trả lỗi nên **ảnh chương không hiện** cho tới khi quota reset; trang, JSON và `/media/*` vẫn chạy. Nếu thường xuyên vượt thì nâng lên Workers Paid (5 USD/tháng) hoặc dùng tên miền riêng. App không có cảnh báo tự động.
- Mặc định trang có **noindex** (meta, header `X-Robots-Tag`, `robots.txt`).
- Mỗi lần Publish, mỗi URL công khai có một file HTML riêng (title, mô tả, canonical, Open Graph, danh sách link) và có `sitemap.xml`; điều này luôn chạy, cờ `INDEXABLE` chỉ quyết định `noindex` và `robots.txt`. Ảnh chương nằm ở `/novel-images/`.
- **Đưa site lên Google (3 bước):**
  1. Đặt `SUBTITLESTUDIO_PUBLISH_INDEXABLE=true` (và `SUBTITLESTUDIO_PUBLISH_SITE_URL` nếu dùng tên miền riêng) trong `.env`, chạy lại app, bấm Publish.
  2. Vào Google Search Console → Add property → URL prefix → xác minh bằng **thẻ HTML**. Chép mã `content` của thẻ vào `SUBTITLESTUDIO_PUBLISH_GOOGLE_VERIFICATION`, Publish lại rồi bấm Verify.
  3. Trong Search Console, gửi `sitemap.xml`.
- Chân trang: "Vietsub by @byZenQN · All videos are the property of their original creators · Updated <năm>".
- Quay lại bản cũ: Cloudflare dashboard → project → **Deployments** → chọn bản trước → **Rollback**.
- Gắn tên miền riêng (tuỳ chọn): project → **Custom domains**.
- Token chỉ nằm trong `.env` (không commit) và chỉ được truyền cho tiến trình `wrangler`; app không ghi token hay output của wrangler vào log.

## Đăng tiểu thuyết (menu Novels)

Menu **Novels** dùng để đăng tiểu thuyết dịch từ **ảnh chụp màn hình** từng trang (gốc tiếng Thái):

1. **New novel**: tên, slug (dùng trong link public), bìa, tác giả gốc, giới thiệu, tag, trạng thái (Ongoing/Completed), credit người dịch, link bản gốc và **Translation profile** (một file `./data/prompts/<Tên>.md`, ghi rõ ngôn ngữ gốc, xưng hô, tên riêng; xem `_example.md`).
2. **Add chapter** → kéo thả ảnh chụp của chương (một hay nhiều ảnh mỗi lần; xếp theo tên file, kéo để đổi thứ tự) → **Translate**. Gemini đọc chữ trong ảnh và dịch, chạy nền; chương dài được tự chia thành nhiều lượt (20 ảnh/lượt).
3. Sửa bản dịch ngay cạnh ảnh gốc → **Save** → **Publish** chương. Chỉ chương **Published** lên trang public.
4. Tên riêng và cách xưng hô nằm trong **Translation profile** của truyện (tab **Profile**; nút Analyze gợi ý chỉnh hồ sơ từ các chỗ bạn đã sửa) và được gửi kèm mỗi lần dịch.
5. Bấm **Publish** (góc phải) như bình thường: mỗi chương Published được **vẽ thành ảnh WebP có watermark** rồi đẩy lên trang public. Trang public **không có text chương**; trang đọc chặn bôi đen, chuột phải, giữ để lưu ảnh, phím tắt copy/lưu/in, in trang và làm mờ khi cửa sổ mất focus. Không chặn được chụp bằng thiết bị khác; watermark để truy nguồn.

- Ảnh chụp gốc ở `./data/media/`; ảnh đã vẽ cho public ở `./data/novel-render/` (cache, xoá được, Publish sẽ vẽ lại).
- `SUBTITLESTUDIO_NOVEL_WATERMARK` trong `.env`: chữ watermark (mặc định `<project>.pages.dev`).
- Free tier Gemini có giới hạn request mỗi ngày: một bộ dài có thể phải dịch rải nhiều ngày; lỗi hết lượt hiện ở chương, bấm **Translate again** sau.
- Cloudflare Pages Free cho tối đa 20.000 file/site; khoảng 300 trang gốc thành ~550 ảnh. Log cảnh báo khi gần chạm giới hạn.

## Dịch Vietsub tự động bằng Gemini

Ở menu **Lấy Engsub**, chọn một **hồ sơ dịch** trong khung dán link rồi bấm **Lấy Engsub**: app lấy Engsub như cũ, sau đó gửi cho Gemini dịch sang tiếng Việt (giữ nguyên timecode). Vietsub dịch xong có nguồn **Gemini** và xem được như Vietsub tự upload.

1. Lấy API key miễn phí ở [Google AI Studio](https://aistudio.google.com/apikey), đặt vào `.env`: `GEMINI_API_KEY=...` rồi `docker compose up -d`.
2. Viết hồ sơ dịch trong `./data/prompts/<Tên>.md` (ví dụ `EmiBonnie.md`): bối cảnh, nhân vật, cách xưng hô, tên riêng, văn phong. Xem mẫu ở `./data/prompts/_example.md` (tự tạo lần đầu app chạy). Tên file chỉ dùng chữ, số, `-`, `_`; file UTF-8, tối đa 20 KB.

Quy tắc:

- Vietsub **tự upload không bao giờ bị Gemini ghi đè**. Muốn dịch bằng Gemini cho video đó thì xoá Vietsub tự upload ở trang Vietsub trước.
- Dán lại link đã có Vietsub thì không gọi Gemini nữa (không tốn lượt); muốn dịch lại thì bấm **Dịch lại**.
- Chỉ dịch video ≤ 3 giờ. Video tới 45 phút là một request; dài hơn thì chia thành các đoạn tối đa 45 phút hoặc 400 câu, dịch lần lượt (từ đoạn 2 có kèm 8 dòng cuối của đoạn trước để giữ mạch). Một đoạn lỗi thì các đoạn đã xong được giữ trong `./data/translate-partial/<id>.json`, bấm **Dịch lại** sẽ dịch tiếp từ đoạn lỗi.
- File lưu ở `./data/subs/`: `<id>.en.srt`, `<id>.vi_auto.srt` (Gemini), `<id>.vi_manual.srt` (bản tự upload, giữ nguyên file gốc).

Lưu ý free tier: nội dung gửi lên có thể được Google dùng để cải thiện sản phẩm; giới hạn số request xem trong AI Studio. Hết lượt thì app báo "Hết lượt miễn phí của Gemini, thử lại sau."

> **Cài đặt trong app (Settings, chỉ admin):** các trường Gemini `model`, `fallback-models`, `thinking-level`, `temperature`, `timeout`, `overload-cooldown` ở bảng trên chỉ là **giá trị mặc định**; có thể ghi đè ở Settings › Gemini (lưu trong bảng `t_app_setting`, có hiệu lực ngay ở yêu cầu kế tiếp, nút Reset quay về giá trị trong `application.yml`). Khoá API vẫn chỉ ở `.env`.

## Sao lưu và khôi phục database (Oracle)

> **Từ 2026-11-18 app tự sao lưu** (Settings › Backups): nút **Backup now** và lịch hằng ngày `subtitle-studio.backup.cron` làm một bản dump Data Pump của schema (`ss-<giờ>.dmp`, giữ 14 bản) và một file zip của `./data` (`data-<giờ>.zip`, giữ 7 bản; không gồm `backups/`, `logs/`, `translate-partial/`, `novel-render/` (cache vẽ lại được), `dev.mv.db`), cả hai trong `data/backups`. Oracle ghi dump qua thư mục bind mount `./data/backups` (`docker/oracle-startdb/10-backup-dir.sql` tạo thư mục Oracle `SS_BACKUP_DIR` mỗi lần container khởi động). Tác vụ Windows `SubtitleStudio DB backup` và các script bên dưới vẫn dùng được như công cụ tay; sau khi deploy nên gỡ tác vụ: `Unregister-ScheduledTask -TaskName 'SubtitleStudio DB backup' -Confirm:$false`.

Dữ liệu chính (video, Vietsub, truyện, profile) nằm trong schema `SUBTITLE_STUDIO` của container Oracle, trong volume Docker `subtitle-studio_oracle-data`. Script sao lưu bằng Oracle Data Pump (`expdp`) chạy **trong container**, chép file `.dmp` ra máy rồi xoá bản trong container (volume không phình ra). Chỉ chạy trên Windows PowerShell 5.1 trở lên; Docker Desktop phải đang chạy và container `oracle` phải `healthy`.

- **Nơi lưu:** `data\backups\ss-<yyyyMMdd-HHmmss>.dmp` (+ `.log` của expdp). Thư mục này nằm trong `data/` nên git bỏ qua. Giữ **14 bản mới nhất**, bản cũ hơn bị xoá.
- **Sao lưu tay:** `powershell -ExecutionPolicy Bypass -File scripts\backup-db.ps1` (chạy từ thư mục nào cũng được). Mã thoát 0 = xong, 1 = lỗi.
- **Xem kết quả:** `data\backups\backup.log`, mỗi lần chạy một dòng: `<giờ ISO> OK ss-….dmp <MB>` hoặc `<giờ ISO> FAILED <lý do ngắn>` (vd `oracle not running`).
- **Tự động mỗi ngày 12:00:** chạy một lần `powershell -ExecutionPolicy Bypass -File scripts\register-backup-task.ps1` để đăng ký tác vụ Windows **`SubtitleStudio DB backup`** (chạy lại script thì cập nhật tác vụ, không tạo thêm). Tác vụ chỉ chạy khi bạn đã đăng nhập Windows (Docker Desktop cần phiên của bạn) và có "chạy ngay khi có thể sau lần lỡ" nên máy tắt lúc 12:00 thì chạy bù khi bật máy. Kiểm tra: `Get-ScheduledTaskInfo -TaskName "SubtitleStudio DB backup"`; gỡ: `Unregister-ScheduledTask -TaskName "SubtitleStudio DB backup"`.
- **Trước mỗi lần deploy** (`docker compose up -d --build`): chạy `scripts\backup-db.ps1`; lỗi thì **dừng deploy**.
- **Mật khẩu:** script không đọc `.env`. Container đã có `ORACLE_PASSWORD` trong môi trường; bên trong container script ghi nó vào file tham số tạm (quyền 600) rồi xoá, nên mật khẩu không nằm trên dòng lệnh, trong log hay trên máy.
- Sao lưu chỉ gồm database. Phụ đề, hồ sơ dịch và ảnh nằm ở `./data/` (`subs/`, `prompts/`, `media/`), hãy chép thư mục này riêng nếu cần.

### Khôi phục

1. **Thử bản sao lưu vào schema tạm** (không đụng dữ liệu thật): `powershell -ExecutionPolicy Bypass -File scripts\restore-db.ps1 -Dump data\backups\ss-….dmp -TargetSchema SS_RESTORE_TEST`. So sánh số dòng từng bảng giữa `SUBTITLE_STUDIO` và `SS_RESTORE_TEST` (SQL Developer hoặc `sqlplus`), xong thì xoá: `drop user SS_RESTORE_TEST cascade;` (đăng nhập `system`).
2. **Khôi phục thật** (mất dữ liệu hiện tại của `SUBTITLE_STUDIO`):
   ```powershell
   docker compose stop subtitle-studio                      # app đang kết nối thì không xoá được schema
   powershell -ExecutionPolicy Bypass -File scripts\restore-db.ps1 -Dump data\backups\ss-….dmp
   docker compose start subtitle-studio
   ```
   Script hỏi gõ `RESTORE`, rồi xoá schema `SUBTITLE_STUDIO` (`drop user … cascade`) và nhập lại từ file dump (user, quyền và mật khẩu app nằm trong dump). Flyway thấy `flyway_schema_history` đã khớp nên không chạy lại migration.
3. Khôi phục sang máy khác: cài stack mới (`docker compose up -d oracle`), chép file `.dmp` sang, chạy `restore-db.ps1` như bước 2.

## Phát triển

**Màu giao diện:** mọi phần giao diện (kể cả toast, tab, thẻ, trang public) dùng 2 màu chủ đạo: **cam #F39A42** (`--brand`: hành động chính, nhấn mạnh, thành công) và **tím #D9A1D9** (`--brand-2`: mục đang chọn, thông tin). Chữ trên hai màu dùng chữ đậm tối (`--on-brand`), không dùng chữ trắng; đỏ chỉ dành cho lỗi/xoá. Token nằm đầu `frontend/src/styles.css`.

```bash
# Backend (cổng 8080)
mvn spring-boot:run

# Frontend có hot reload (cổng 5173, gọi /api sang 8080). Cần Node LTS.
cd frontend
npm install
npm run dev
```

| Lệnh | Việc |
|---|---|
| `mvn test` | Test backend (JUnit) và frontend (Vitest) |
| `mvn test -Dskip.npm` | Chỉ test backend |
| `cd frontend && npm test` | Chỉ test frontend |
| `mvn package` | Build jar có sẵn frontend bên trong |

Stack: Java 21, Spring Boot 3.5, Spring Data JPA + H2, React 19 + Vite + TypeScript.
Quy ước làm việc trong repo: [CLAUDE.md](CLAUDE.md). Tiến độ: [PROGRESS.md](PROGRESS.md).

## API

| Method | Path | Mô tả |
|---|---|---|
| POST | `/api/videos` | Body `{"url": "..."}`. 201 nếu mới lấy, 200 nếu đã có |
| GET | `/api/videos` | Danh sách video, mới nhất trước |
| GET | `/api/videos/{id}` | Thông tin một video |
| GET | `/api/videos/{id}/cues` | Danh sách câu phụ đề |
| GET | `/api/videos/{id}/subtitle.srt` | Tải file `.srt` (`?bom=true` để thêm BOM) |
| DELETE | `/api/videos/{id}` | Xoá video, phụ đề (cả Vietsub) và file `.vtt` |
| POST | `/api/vietsub` | `multipart/form-data`: `url` (link hoặc mã video) + `file` (.srt tiếng Việt, tối đa 5 MB). Thêm hoặc thay Vietsub |
| GET | `/api/videos/{id}/vietsub` | Danh sách câu Vietsub `{startMs, endMs, text}` |
| GET | `/api/videos/{id}/subtitle.vi.srt` | Tải Vietsub đang lưu thành file `.vi.srt` (`?bom=true` để thêm BOM) |
| DELETE | `/api/videos/{id}/vietsub` | Xoá Vietsub |
| GET | `/api/profiles` | 3 profile `{slug, displayName}` (EmiBonnie, Emi, Bonnie) |
| GET | `/api/profiles/{slug}` | Profile kèm các khối theo thứ tự |
| POST | `/api/profiles/{slug}/blocks` | Thêm khối vào cuối (201) |
| PUT | `/api/profiles/{slug}/blocks/{id}` | Thay nội dung khối (không đổi loại) |
| DELETE | `/api/profiles/{slug}/blocks/{id}` | Xoá khối (và ảnh không còn dùng) |
| POST | `/api/profiles/{slug}/blocks/{id}/move` | Body `{"direction":"UP"\|"DOWN"}`, trả về danh sách khối mới |
| POST | `/api/media` | `multipart/form-data` field `file`: upload ảnh, trả `{id, url}` (201) |
| GET | `/api/media/{id}` | File ảnh |
| GET | `/api/playlists` | Danh sách playlist, mới sửa trước: `{id, name, description, videoCount, thumbnailUrl, updatedAt}`. Thêm `?videoId=…` thì mỗi playlist có `containsVideo` |
| POST | `/api/playlists` | Body `{"name": "...", "description": "..."}` (mô tả tuỳ chọn). Tạo playlist (201) |
| GET | `/api/playlists/{id}` | Playlist kèm `videos` theo thứ tự |
| PATCH | `/api/playlists/{id}` | Body `{name?, description?}`: đổi tên / mô tả (field vắng mặt thì giữ nguyên) |
| DELETE | `/api/playlists/{id}` | Xoá playlist (video và Vietsub giữ nguyên), 204 |
| POST | `/api/playlists/{id}/videos` | Body `{"videoId": "..."}`: thêm video có Vietsub vào cuối; đã có thì giữ nguyên vị trí |
| DELETE | `/api/playlists/{id}/videos/{videoId}` | Gỡ video (các video sau dồn lên), 204; không có cũng 204 |
| PUT | `/api/playlists/{id}/order` | Body `{"videoIds": [...]}`: thứ tự mới, phải gồm đúng đủ các video đang có |
| GET | `/api/publish` | Trạng thái Publish `{status: IDLE\|PUBLISHING\|DONE\|FAILED, configured, lastPublishedAt, url, error}` |
| POST | `/api/publish` | Bắt đầu Publish chạy nền (202 + trạng thái) |

Lỗi trả về dạng `application/problem+json` với field `code`: `INVALID_URL` (400), `NO_ENGLISH_SUBTITLE` (422), `VIDEO_NOT_FOUND` (404), `YTDLP_FAILED` (502), `YTDLP_TIMEOUT` (504), `INVALID_SRT` (400), `FILE_TOO_LARGE` (413), `NO_VIETSUB` (404), `PROFILE_NOT_FOUND` (404), `BLOCK_NOT_FOUND` (404), `INVALID_BLOCK` (400, kèm `errors: [{field, message}]`), `INVALID_MEDIA` (400), `MEDIA_TOO_LARGE` (413), `MEDIA_NOT_FOUND` (404), `PLAYLIST_NOT_FOUND` (404), `INVALID_PLAYLIST` (400, kèm `errors: [{field, message}]`), `VIDEO_HAS_NO_VIETSUB` (409), `INVALID_PLAYLIST_ORDER` (400), `PUBLISH_IN_PROGRESS` (409), `PUBLISH_NOT_CONFIGURED` (503), `INTERNAL_ERROR` (500).

## Khi gặp lỗi

**Xem log:**

- File: `./data/logs/app.log` (còn giữ sau khi build lại container). Xoay vòng mỗi ngày hoặc khi quá 10 MB thành `app.log.YYYY-MM-DD.N.gz`, giữ 14 ngày, tối đa 200 MB.
- Trực tiếp từ container: `docker compose logs -f subtitle-studio` (hoặc Docker Desktop → Containers → Logs).

- **`YTDLP_FAILED` với video vẫn xem được bình thường:** YouTube thay đổi thường xuyên, yt-dlp phải cập nhật theo.
  - Docker: tăng `YTDLP_VERSION` trong `Dockerfile` lên bản mới nhất rồi `docker compose up -d --build`.
  - Chạy trực tiếp: `yt-dlp -U` (hoặc `winget upgrade yt-dlp.yt-dlp`).
- **Video giới hạn tuổi, riêng tư hoặc chỉ dành cho hội viên:** chưa hỗ trợ (cần cookies), app sẽ báo `YTDLP_FAILED`.
- **`Could not start yt-dlp`:** yt-dlp chưa có trong `PATH`, hoặc đặt `SUBTITLESTUDIO_YTDLP_PATH` trỏ tới file chạy.
- **Dịch Gemini báo "Gemini returned missing or mismatched lines (x/y valid)":** Gemini thỉnh thoảng trả câu trả lời thiếu hoặc sai block; app giữ các dòng đúng và tự hỏi lại riêng các dòng thiếu (tối đa 2 lần); id thừa bị bỏ qua. Còn thiếu sau đó thì app từ chối để không lưu Vietsub sai. Bấm **Translate again** (thường thành công ở lần sau). Muốn biết kiểu hỏng, tìm trong `app.log`:
  - `Translation of <id video> failed: …` cho biết video nào;
  - `Gemini <model> returned an invalid answer: items=… valid=… missing=… extra=… duplicated=… blank=… missingIds=[…]` cho biết model nào và hỏng thế nào (thiếu/gộp block → `missing` lớn; đánh lại id → `extra` lớn; bỏ trống → `blank` lớn). Log không chứa nội dung phụ đề.
  - `Gemini <model> translated <n> lines`: lần dịch thành công, kèm model đã trả lời (model chính hay model dự phòng khi model chính quá tải).

## Lưu ý bản quyền

Chỉ dùng cho mục đích cá nhân. Phụ đề thuộc về người đăng video; không công khai file phụ đề của video người khác. Riêng `data/prompts/` và `data/subs/` được commit vào git theo lựa chọn của chủ repo (2026-11-10) dù repo công khai; phần còn lại của `data/` (DB dev, logs, media, novel-render) nằm trong `.gitignore`, đừng commit.
