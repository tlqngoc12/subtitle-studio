package com.subtitlestudio.oracle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.subtitlestudio.novel.SavedReplacement;
import com.subtitlestudio.novel.SavedReplacementDto;
import com.subtitlestudio.novel.SavedReplacementRepository;
import com.subtitlestudio.novel.SavedReplacementService;
import com.subtitlestudio.profile.BlockDto;
import com.subtitlestudio.profile.BlockRequest;
import com.subtitlestudio.profile.BlockType;
import com.subtitlestudio.profile.ItemRequest;
import com.subtitlestudio.profile.MediaRepository;
import com.subtitlestudio.profile.ProfileBlockRepository;
import com.subtitlestudio.profile.ProfileService;
import com.subtitlestudio.subtitle.SourceType;
import com.subtitlestudio.video.CueEntity;
import com.subtitlestudio.video.CueRepository;
import com.subtitlestudio.video.EditStatus;
import com.subtitlestudio.video.ViSource;
import com.subtitlestudio.video.SubtitleService;
import com.subtitlestudio.video.ViCueEntity;
import com.subtitlestudio.video.ViCueRepository;
import com.subtitlestudio.video.ViCue;
import com.subtitlestudio.video.Video;
import com.subtitlestudio.video.VietsubService;
import com.subtitlestudio.video.VietsubTextRequest;
import com.subtitlestudio.video.VideoRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Persistence on real Oracle, with the real "oracle" profile (Flyway placeholders, Hibernate validate).
 * The container's URL and credentials replace the profile's datasource via @ServiceConnection.
 */
// No backup schedule: the fixed clock is in the past, so the make-up backup would run at once, fail in this container
// and leave its Data Pump master table (SS_BACKUP_*) in the schema that onlyFlywayCreatesTables lists.
@SpringBootTest(properties = {"SUBTITLESTUDIO_DB_USER=unused", "SUBTITLESTUDIO_DB_PASSWORD=unused",
        "subtitle-studio.backup.cron="})
@ActiveProfiles("oracle")
@Import({OracleTestContainer.Config.class, PersistenceOracleIT.FixedClockConfig.class})
class PersistenceOracleIT {

    private static final Instant AT = Instant.parse("2026-11-03T01:02:03.123456Z");
    private static final String ID = "ORACLE00001";

    /** A clock with sub-microsecond digits: Oracle rounds them, so a stored and a returned value could differ. */
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-11-09T10:00:00.1234567Z"), ZoneOffset.UTC);
        }
    }

    @DynamicPropertySource
    static void dataDir(DynamicPropertyRegistry registry) {
        try {
            Path dir = Files.createTempDirectory("subtitle-studio-oracle-it");
            registry.add("subtitle-studio.data-dir", dir::toString);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Autowired
    private SavedReplacementService savedReplacements;

    @Autowired
    private SavedReplacementRepository savedReplacementRepository;

    @Autowired
    private VietsubService vietsubService;

    @Autowired
    private VideoRepository videos;

    @Autowired
    private CueRepository cues;

    @Autowired
    private ViCueRepository viCues;

    @Autowired
    private SubtitleService subtitleService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ProfileService profileService;

    @Autowired
    private ProfileBlockRepository blocks;

    @Autowired
    private MediaRepository media;

    @Autowired
    private com.subtitlestudio.photo.PhotoService photoService;

    @Autowired
    private com.subtitlestudio.photo.PhotoPostRepository photoPosts;

    @Autowired
    private com.subtitlestudio.profile.MediaService mediaService;

    @Autowired
    private com.subtitlestudio.work.WorkService workService;

    @Autowired
    private com.subtitlestudio.work.WorkRepository workRepository;

    @Autowired
    private com.subtitlestudio.fanfic.FanficRepository fanficRepository;

    @Autowired
    private com.subtitlestudio.novel.NovelRepository novelRepository;

    @Autowired
    private com.subtitlestudio.novel.ChapterRepository chapterRepository;

    @Autowired
    private com.subtitlestudio.novel.ChapterPageRepository chapterPageRepository;

    @Autowired
    private com.subtitlestudio.novel.ChapterImageRepository chapterImageRepository;

    @AfterEach
    void cleanUp() {
        chapterImageRepository.deleteAll();
        fanficRepository.deleteAll();
        photoPosts.deleteAll();
        workRepository.deleteAll();
        blocks.deleteAll();
        media.deleteAll();
        viCues.deleteAll();
        cues.deleteAll();
        videos.deleteAll();
    }

    @Test
    void migratesAndValidatesOnOracle() {
        assertThat(jdbc.queryForObject(
                "select count(*) from \"flyway_schema_history\" where \"success\" = 1", Integer.class))
                .isGreaterThanOrEqualTo(1);
    }

    @Test
    void onlyFlywayCreatesTables() {
        // Hibernate creates HTE_* global temporary tables on Oracle at startup unless told not to.
        assertThat(jdbc.queryForList("select table_name from user_tables order by table_name", String.class))
                .containsExactly("CUE", "T_APP_SETTING", "T_CHAPTER", "T_CHAPTER_IMAGE", "T_CHAPTER_PAGE", "T_FANFIC", "T_MEDIA", "T_NOVEL",
                        "T_PERSON", "T_PHOTO_POST", "T_PHOTO_POST_PROFILE", "T_PLAYLIST", "T_PLAYLIST_ITEM", "T_PROFILE", "T_PROFILE_BANNER_IMAGE", "T_PROFILE_BLOCK",
                        "T_PROFILE_BLOCK_ITEM", "T_SAVED_REPLACEMENT", "T_WORK", "T_WORK_CATEGORY", "T_WORK_CREDIT", "T_WORK_LINK", "VIDEO",
                        "VI_CUE", "flyway_schema_history");
    }

    @Test
    void seedsThreeProfilesOnOracle() {
        assertThat(jdbc.queryForList("select slug from t_profile order by id", String.class))
                .containsExactly("emibonnie", "emi", "bonnie");
    }

    @Test
    void storesThaiEmojiMarkdownClob() {
        String line = "เอมี่-บอนนี่ 💕 Tiếng Việt có dấu ữ ầ ọ\n";
        String body = line.repeat(50_000 / line.length() + 1).substring(0, 50_000);
        String label = "เ".repeat(200);

        profileService.addBlock("emi", new BlockRequest(BlockType.TEXT, null, body, null, null, null, null));
        profileService.addBlock("emi", new BlockRequest(BlockType.FACTS, null, null, null, null, null,
                List.of(new ItemRequest(label, "13/05/1999", null))));

        List<BlockDto> loaded = profileService.get("emi").blocks();
        assertThat(loaded.get(0).body()).isEqualTo(body);
        assertThat(loaded.get(1).items().get(0).label()).isEqualTo(label);
    }

    @Test
    void storesChipsBlockAndSeedsProfileKindsOnOracle() {
        BlockDto chips = profileService.addBlock("emi", new BlockRequest(BlockType.CHIPS, "Hobbies", null, null, null,
                null, List.of(new ItemRequest("Reading", null, null), new ItemRequest("Travel", null, null))));

        assertThat(profileService.get("emi").blocks().get(0).items()).hasSize(2);
        profileService.deleteBlock("emi", chips.id());
        assertThat(jdbc.queryForList("select slug || ':' || kind || ':' || sort_order from t_profile order by sort_order",
                String.class)).containsExactly("emibonnie:GROUP:0", "emi:MEMBER:1", "bonnie:MEMBER:2");
    }

    @Test
    void storesPhotoPostWithDatesAndProfilesOnOracle() throws Exception {
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(40, 60, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "png", png);
        long mediaId = mediaService.storeResized("a.png", png.toByteArray(), 1600).getId();

        com.subtitlestudio.photo.PhotoPostDto saved = photoService.create(new com.subtitlestudio.photo.PhotoPostRequest(
                "https://www.instagram.com/p/DQx1abc/", mediaId, "เอมี่ Fan meeting",
                java.time.LocalDate.parse("2026-10-31"),
                com.subtitlestudio.photo.PhotoSource.FAN, 4, List.of("emibonnie", "emi")));

        com.subtitlestudio.photo.PhotoPostDto loaded = photoService.list().get(0);
        assertThat(loaded.id()).isEqualTo(saved.id());
        assertThat(loaded.takenOn()).isEqualTo(java.time.LocalDate.parse("2026-10-31"));
        assertThat(loaded.profiles()).containsExactly("emibonnie", "emi");
        assertThat(loaded.width()).isEqualTo(40);
        assertThatThrownBy(() -> jdbc.update("update t_photo_post set source = 'X'")).isInstanceOf(Exception.class);
    }

    @Test
    void storesFanficDescriptionWithAstralCharactersOnOracle() {
        String bold = new String(Character.toChars(0x1D649)) + new String(Character.toChars(0x1D664));
        String description = (bold + " " + new String(Character.toChars(0x1F495)) + " Tiếng Việt, เอมี่ ").repeat(300);
        com.subtitlestudio.fanfic.Fanfic f = new com.subtitlestudio.fanfic.Fanfic(AT);
        f.set("396487502", "https://www.wattpad.com/story/396487502", bold + " title", "emibonnie", description,
                "gl romance", null, null, 51029, 2167, 28, 15739, true, AT, AT);
        long id = fanficRepository.saveAndFlush(f).getId();

        com.subtitlestudio.fanfic.Fanfic loaded = fanficRepository.findById(id).orElseThrow();
        assertThat(loaded.getDescription()).isEqualTo(description);
        assertThat(loaded.getTitle()).isEqualTo(bold + " title");
        assertThat(loaded.isCompleted()).isTrue();
        assertThat(loaded.getStoryUpdatedAt()).isEqualTo(AT);
        assertThatThrownBy(() -> jdbc.update("update t_fanfic set completed = 2")).isInstanceOf(Exception.class);
    }

    @Test
    void storesSeveralWorkCategoriesInOrderOnOracle() {
        com.subtitlestudio.work.WorkCategory film = com.subtitlestudio.work.WorkCategory.FILM_TV;
        com.subtitlestudio.work.WorkCategory music = com.subtitlestudio.work.WorkCategory.MUSIC;
        com.subtitlestudio.work.WorkDto saved = workService.create(new com.subtitlestudio.work.WorkRequest("Love Story",
                null, null, List.of(music, film), null, null, null, List.of(), List.of()));

        assertThat(workService.get(saved.id()).categories()).containsExactly(music, film);
        assertThat(workService.update(saved.id(), new com.subtitlestudio.work.WorkRequest("Love Story", null, null,
                List.of(film, music), null, null, null, List.of(), List.of())).categories()).containsExactly(film, music);
        assertThat(jdbc.queryForList("select category || ':' || position from t_work_category where work_id = ? "
                + "order by position", String.class, saved.id())).containsExactly("FILM_TV:1", "MUSIC:2");
        assertThatThrownBy(() -> jdbc.update("update t_work_category set category = 'X'")).isInstanceOf(Exception.class);
        workService.delete(saved.id());
        assertThat(jdbc.queryForObject("select count(*) from t_work_category", Integer.class)).isZero();
    }

    @Test
    void cascadesBlockItemsOnOracle() {
        BlockDto links = profileService.addBlock("emi", new BlockRequest(BlockType.LINKS, null, null, null, null, null,
                List.of(new ItemRequest("A", "https://a.example", null), new ItemRequest("B", "https://b.example", null),
                        new ItemRequest("C", "https://c.example", null))));

        profileService.deleteBlock("emi", links.id());

        assertThat(jdbc.queryForObject("select count(*) from t_profile_block_item", Integer.class)).isZero();
    }

    @Test
    void rejectsUnknownViSource() {
        videos.save(video(ID, "t"));

        assertThatThrownBy(() -> jdbc.update("update video set vi_source = 'X' where id = ?", ID))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void theNotebookColumnsAreGoneAfterV26() {
        assertThat(jdbc.queryForList("select column_name from user_tab_columns where table_name = 'T_NOVEL' "
                + "and column_name like 'NOTEBOOK%'", String.class)).isEmpty();
        assertThat(jdbc.queryForList("select sequence_name from user_sequences where sequence_name like '%NOTEBOOK%'",
                String.class)).isEmpty();
    }

    @Test
    void novelChapterMetadataQueriesRunOnOracle() throws IOException {
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(40, 60, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "png", png);
        com.subtitlestudio.profile.Media m = mediaService.storeResized("c.png", png.toByteArray(), 1600);
        com.subtitlestudio.novel.Novel n = novelRepository.save(new com.subtitlestudio.novel.Novel("meta-it", "Meta",
                com.subtitlestudio.novel.NovelStatus.ONGOING, java.time.Instant.parse("2026-11-16T10:00:00Z")));
        com.subtitlestudio.novel.Novel empty = novelRepository.save(new com.subtitlestudio.novel.Novel("meta-empty-it",
                "Empty", com.subtitlestudio.novel.NovelStatus.ONGOING, java.time.Instant.parse("2026-11-16T10:00:00Z")));
        java.time.Instant published = java.time.Instant.parse("2026-11-16T11:00:00Z");
        com.subtitlestudio.novel.Chapter one = new com.subtitlestudio.novel.Chapter(n, 1, "One", published);
        one.setPublishStatus(com.subtitlestudio.novel.ChapterPublishStatus.PUBLISHED);
        one.setPublishedAt(published);
        com.subtitlestudio.novel.Chapter two = new com.subtitlestudio.novel.Chapter(n, 2, "Two", published);
        one = chapterRepository.save(one);
        two = chapterRepository.save(two);
        chapterPageRepository.save(new com.subtitlestudio.novel.ChapterPage(one, 1, m));
        try {
            assertThat(chapterRepository.chapterStats(n.getId())).isEqualTo(
                    new com.subtitlestudio.novel.NovelChapterStats(n.getId(), 2, 1, published));
            assertThat(chapterRepository.chapterStats(empty.getId())).isNull();
            assertThat(chapterRepository.chapterStats()).extracting(com.subtitlestudio.novel.NovelChapterStats::novelId)
                    .contains(n.getId()).doesNotContain(empty.getId());
            assertThat(chapterRepository.findRowsByNovel(n.getId()))
                    .extracting(com.subtitlestudio.novel.ChapterRow::chapterNo).containsExactly(1, 2);
            assertThat(chapterRepository.maxPublishedChapterNo(n.getId())).isEqualTo(1);
            assertThat(chapterRepository.findIdsBefore(n.getId(), 2)).containsExactly(one.getId());
            assertThat(chapterPageRepository.countPerChapter(n.getId())).hasSize(1);
            assertThat(((Number) chapterPageRepository.countPerChapter(n.getId()).get(0)[1]).longValue()).isEqualTo(1);
        } finally {
            chapterPageRepository.deleteAll();
            chapterRepository.deleteAll();
            novelRepository.deleteById(n.getId());
            novelRepository.deleteById(empty.getId());
        }
    }

    @Test
    void anOriginalNovelIsAcceptedByTheSourceTypeConstraintOnOracle() {
        com.subtitlestudio.novel.Novel n = new com.subtitlestudio.novel.Novel("original-it", "Mine",
                com.subtitlestudio.novel.NovelStatus.ONGOING, java.time.Instant.parse("2026-11-18T10:00:00Z"));
        n.setSourceType(com.subtitlestudio.novel.NovelSourceType.ORIGINAL);
        n.setSourceLanguage("vi");
        n = novelRepository.save(n);
        try {
            assertThat(novelRepository.findById(n.getId()).orElseThrow().getSourceType())
                    .isEqualTo(com.subtitlestudio.novel.NovelSourceType.ORIGINAL);
        } finally {
            novelRepository.deleteById(n.getId());
        }
    }

    @Test
    void chapterImageTableCascadesWithItsChapterOnOracle() throws IOException {
        java.io.ByteArrayOutputStream png = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(20, 30, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "png", png);
        com.subtitlestudio.profile.Media m = mediaService.storeResized("i.png", png.toByteArray(), 1600);
        com.subtitlestudio.novel.Novel n = novelRepository.save(new com.subtitlestudio.novel.Novel("image-it", "Img",
                com.subtitlestudio.novel.NovelStatus.ONGOING, java.time.Instant.parse("2026-11-16T10:00:00Z")));
        com.subtitlestudio.novel.Chapter c = chapterRepository.save(new com.subtitlestudio.novel.Chapter(n, 1, "One",
                java.time.Instant.parse("2026-11-16T11:00:00Z")));
        chapterImageRepository.save(new com.subtitlestudio.novel.ChapterImage(c, m, "https://img.wattpad.com/i.jpg", 1));
        try {
            assertThat(media.isReferenced(m.getId())).isTrue();
            assertThat(chapterImageRepository.findByChapterIdOrderByPosition(c.getId())).hasSize(1);
            jdbc.update("delete from t_chapter where id = ?", c.getId());
            assertThat(jdbc.queryForObject("select count(*) from t_chapter_image", Integer.class)).isZero();
            assertThat(media.isReferenced(m.getId())).isFalse();
        } finally {
            chapterImageRepository.deleteAll();
            chapterRepository.deleteAll();
            novelRepository.deleteById(n.getId());
        }
    }

    @Test
    void storesEditStatusAndRejectsUnknownValue() {
        videos.save(video(ID, "t"));

        assertThatThrownBy(() -> jdbc.update("update video set edit_status = 'X' where id = ?", ID))
                .isInstanceOf(DataIntegrityViolationException.class);
        jdbc.update("update video set edit_status = 'DONE' where id = ?", ID);
        assertThat(videos.findById(ID).orElseThrow().getEditStatus())
                .isEqualTo(com.subtitlestudio.video.EditStatus.DONE);
    }

    @Test
    void storesALongDescriptionInTheClobColumn() {
        String description = "Dàn diễn viên ạ 😀\n".repeat(600); // far beyond a VARCHAR2 limit
        Video v = video(ID, "t");
        v.setDescription(description);
        videos.save(v);

        assertThat(videos.findById(ID).orElseThrow().getDescription()).isEqualTo(description);
    }

    @Test
    void storesEmojiAndLongThaiTitle() {
        String title = "ก".repeat(480) + "😀🎬🍓";
        videos.save(video(ID, title));

        assertThat(videos.findById(ID).orElseThrow().getTitle()).isEqualTo(title);
    }

    @Test
    void storesThousandCharVietnameseCue() {
        Video v = videos.save(video(ID, "t"));
        viCues.save(new ViCueEntity(v, 0, 0, 1_000, "ạ".repeat(1000)));

        assertThat(viCues.findByVideo_IdOrderByIdxAsc(ID).get(0).toViCue().text()).hasSize(1000);
    }

    @Test
    void savesAndReadsThousandsOfCuesInOrder() {
        Video v = videos.save(video(ID, "t"));
        cues.saveAll(IntStream.range(0, 3_200)
                .mapToObj(i -> new CueEntity(v, i, i * 1_000L, i * 1_000L + 900, "line " + i))
                .toList());

        List<CueEntity> loaded = cues.findByVideo_IdOrderByIdxAsc(ID);
        assertThat(loaded).hasSize(3_200);
        assertThat(loaded.get(3_199).toCue().startMs()).isEqualTo(3_199_000L);
    }

    @Test
    void deletesVideoWithEnglishAndVietsub() {
        Video v = videos.save(video(ID, "t"));
        cues.saveAll(List.of(new CueEntity(v, 0, 0, 1_000, "a"), new CueEntity(v, 1, 1_000, 2_000, "b")));
        viCues.saveAll(List.of(new ViCueEntity(v, 0, 0, 1_000, "a"), new ViCueEntity(v, 1, 1_000, 2_000, "b")));

        subtitleService.delete(ID);

        assertThat(videos.findById(ID)).isEmpty();
        assertThat(cues.findByVideo_IdOrderByIdxAsc(ID)).isEmpty();
        assertThat(viCues.findByVideo_IdOrderByIdxAsc(ID)).isEmpty();
    }

    @Test
    void roundTripsInstantWithMicroseconds() {
        videos.save(video(ID, "t"));

        assertThat(videos.findById(ID).orElseThrow().getFetchedAt()).isEqualTo(AT);
    }

    @Test
    void blankTextNeverReachesOracle() {
        Video v = videos.save(video(ID, "t"));

        // Oracle stores '' as NULL, so a blank cue breaks NOT NULL: blank text must be filtered before saving.
        assertThatThrownBy(() -> cues.saveAndFlush(new CueEntity(v, 0, 0, 1_000, "")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void secondVietsubTextSaveWithTheReturnedTimestampIsNotStale() {
        videos.save(video(ID, "t"));
        vietsubService.saveAuto(ID, List.of(new ViCue(0, 1_000, "a"), new ViCue(1_000, 2_000, "b")), "p");
        Instant base = videos.findById(ID).orElseThrow().getViUpdatedAt();

        Video first = vietsubService.saveText(ID, new VietsubTextRequest(base, List.of(
                new VietsubTextRequest.LineText(0, "A"), new VietsubTextRequest.LineText(1, "b"))));
        Video second = vietsubService.saveText(ID, new VietsubTextRequest(first.getViUpdatedAt(), List.of(
                new VietsubTextRequest.LineText(0, "A"), new VietsubTextRequest.LineText(1, "B"))));

        assertThat(second.getViUpdatedAt()).isEqualTo(videos.findById(ID).orElseThrow().getViUpdatedAt());
    }

    @Test
    void findsEveryFinishedHandMadeVideoOfAProfileWithoutAnExcludedId() {
        videos.save(correctionVideo("CORR0000001", "EmiBonnie", EditStatus.DONE, ViSource.MANUAL, "2026-11-01T00:00:00Z"));
        videos.save(correctionVideo("CORR0000002", "EmiBonnie", EditStatus.DONE, ViSource.MANUAL, "2026-11-05T00:00:00Z"));
        videos.save(correctionVideo("CORR0000003", "EmiBonnie", EditStatus.IN_PROGRESS, ViSource.MANUAL, "2026-11-06T00:00:00Z"));
        videos.save(correctionVideo("CORR0000004", "EmiBonnie", EditStatus.DONE, ViSource.AUTO, "2026-11-06T00:00:00Z"));
        videos.save(correctionVideo("CORR0000005", "Emi", EditStatus.DONE, ViSource.MANUAL, "2026-11-06T00:00:00Z"));

        // Oracle reads '' as NULL, so an "exclude nothing" id of '' would match no row at all: this query has no such id.
        assertThat(videos.findCorrectionVideos("EmiBonnie")).extracting(Video::getId)
                .containsExactly("CORR0000002", "CORR0000001");
    }

    private static Video correctionVideo(String id, String profile, EditStatus status, ViSource source, String savedAt) {
        Video v = video(id, "t");
        v.translationSucceeded(profile, "m");
        v.setEditStatus(status);
        v.updateVietsub(1, Instant.parse(savedAt), source);
        return v;
    }

    private static Video video(String id, String title) {
        Video v = new Video(id);
        v.update(title, null, 60, "en", SourceType.MANUAL, 0, AT);
        return v;
    }

    /** Oracle stores "" as NULL: the duplicate lookup and the unique key must still see "replace with nothing". */
    @Test
    void savedReplacementsSurviveOraclesEmptyString() {
        SavedReplacementDto deleting = savedReplacements.save("Mai", "", false);
        SavedReplacementDto spaces = savedReplacements.save(" ", "  ", true);

        assertThat(savedReplacements.save("Mai", "", false)).isEqualTo(deleting);
        assertThat(savedReplacements.save(" ", "  ", true)).isEqualTo(spaces);
        assertThat(savedReplacements.list()).containsExactlyInAnyOrder(deleting, spaces);
        assertThatThrownBy(() -> savedReplacementRepository.saveAndFlush(
                new SavedReplacement("Mai", "", false, AT))).isInstanceOf(DataIntegrityViolationException.class);

        savedReplacements.delete(deleting.id());
        savedReplacements.delete(spaces.id());
        savedReplacements.delete(spaces.id());
        assertThat(savedReplacements.list()).isEmpty();
    }
}
