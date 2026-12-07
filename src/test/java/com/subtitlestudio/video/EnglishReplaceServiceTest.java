package com.subtitlestudio.video;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.subtitlestudio.config.SubtitleStudioProperties;
import com.subtitlestudio.subtitle.CaptionNormalizer;
import com.subtitlestudio.subtitle.InvalidSrtException;
import com.subtitlestudio.subtitle.SourceType;
import com.subtitlestudio.subtitle.SrtParser;
import com.subtitlestudio.subtitle.SrtWriter;
import com.subtitlestudio.subtitle.VttParser;
import com.subtitlestudio.translate.PartialTranslationStore;
import com.subtitlestudio.translate.TranslationInProgressException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({EnglishReplaceService.class, SrtParser.class, VttParser.class, CaptionNormalizer.class, SrtWriter.class,
        SubtitleFileStore.class, PartialTranslationStore.class, EnglishReplaceServiceTest.Config.class})
class EnglishReplaceServiceTest {

    private static final String ID = "dQw4w9WgXcQ";
    private static final Instant NOW = Instant.parse("2026-12-07T10:00:00Z");
    private static final Path DATA_DIR = createDataDir();
    private static final Path SUBS_DIR = DATA_DIR.resolve("subs");

    @DynamicPropertySource
    static void dataDir(DynamicPropertyRegistry registry) {
        registry.add("subtitle-studio.data-dir", DATA_DIR::toString);
    }

    private static Path createDataDir() {
        try {
            return Files.createTempDirectory("english-replace-test");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @TestConfiguration
    @EnableConfigurationProperties(SubtitleStudioProperties.class)
    static class Config {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    @Autowired private EnglishReplaceService service;
    @Autowired private VideoRepository videos;
    @Autowired private CueRepository cues;
    @Autowired private ViCueRepository viCues;
    @Autowired private PartialTranslationStore partials;
    @Autowired private TestEntityManager em;

    @BeforeEach
    void setUp() throws IOException {
        Files.createDirectories(SUBS_DIR);
        for (String suffix : List.of("en", "vi_auto", "vi_manual")) {
            Files.deleteIfExists(SUBS_DIR.resolve(ID + "." + suffix + ".srt"));
        }
    }

    private Video seed(ViSource viSource, TranslationStatus status) {
        Video v = new Video(ID);
        v.update("Title", "Channel", 60, "en", SourceType.AUTO, 2, NOW);
        v = videos.saveAndFlush(v);
        cues.save(new CueEntity(v, 0, 0, 1000, "old one"));
        cues.save(new CueEntity(v, 1, 1000, 2000, "old two"));
        if (viSource != null) {
            viCues.save(new ViCueEntity(v, 0, 500, 1500, "cu"));
            v.updateVietsub(1, NOW, viSource);
        }
        if (viSource == ViSource.AUTO) {
            v.translationSucceeded("EmiBonnie", "gemini-x");
        }
        if (status == TranslationStatus.TRANSLATING) {
            v.translationSucceeded("EmiBonnie", "gemini-x");
            setStatus(v, status);
        }
        videos.saveAndFlush(v);
        em.clear();
        return v;
    }

    private void setStatus(Video v, TranslationStatus status) {
        em.getEntityManager().createNativeQuery("update video set translation_status = ?1 where id = ?2")
                .setParameter(1, status.name()).setParameter(2, v.getId()).executeUpdate();
    }

    private static byte[] srt(String... blocks) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < blocks.length; i++) {
            sb.append(i + 1).append('\n').append(blocks[i]).append("\n\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static final byte[] NEW_SRT = srt("00:00:01,000 --> 00:00:02,000\nHello there",
            "00:00:03,000 --> 00:00:04,000\nSecond line");

    @Test
    void replacesCuesRewritesFileAndDropsAutoTranslation() throws IOException {
        seed(ViSource.AUTO, null);
        Files.writeString(SUBS_DIR.resolve(ID + ".vi_auto.srt"), "old vi");
        partials.save(ID, new PartialTranslationStore.Partial("EmiBonnie", 2, List.of()));

        Video result = service.replace(ID, NEW_SRT);
        em.flush();
        em.clear();

        List<CueEntity> stored = cues.findByVideo_IdOrderByIdxAsc(ID);
        assertThat(stored).extracting(CueEntity::toCue).extracting("text").containsExactly("Hello there", "Second line");
        assertThat(stored).extracting("idx").containsExactly(0, 1);
        assertThat(result.getCueCount()).isEqualTo(2);
        assertThat(Files.readString(SUBS_DIR.resolve(ID + ".en.srt"))).contains("Hello there").doesNotContain("old");
        assertThat(SUBS_DIR.resolve(ID + ".vi_auto.srt")).doesNotExist();
        assertThat(partials.load(ID)).isEmpty();
        assertThat(viCues.findByVideo_IdOrderByIdxAsc(ID)).isEmpty();
        Video v = videos.findById(ID).orElseThrow();
        assertThat(v.getViCueCount()).isZero();
        assertThat(v.getViSource()).isNull();
        assertThat(v.getTranslationStatus()).isNull();
        assertThat(v.getTranslationProfile()).isNull();
        assertThat(v.getTranslationModel()).isNull();
        assertThat(v.getTranslationError()).isNull();
        assertThat(v.getCueCount()).isEqualTo(2);
    }

    @Test
    void keepsManualVietsubAndItsFile() throws IOException {
        seed(ViSource.MANUAL, null);
        Files.writeString(SUBS_DIR.resolve(ID + ".vi_manual.srt"), "mine");

        service.replace(ID, NEW_SRT);
        em.flush();
        em.clear();

        assertThat(viCues.findByVideo_IdOrderByIdxAsc(ID)).hasSize(1);
        Video v = videos.findById(ID).orElseThrow();
        assertThat(v.getViSource()).isEqualTo(ViSource.MANUAL);
        assertThat(v.getViCueCount()).isEqualTo(1);
        assertThat(Files.readString(SUBS_DIR.resolve(ID + ".vi_manual.srt"))).isEqualTo("mine");
    }

    @Test
    void refusesWhileTranslating() {
        seed(null, TranslationStatus.TRANSLATING);

        assertThatThrownBy(() -> service.replace(ID, NEW_SRT)).isInstanceOf(TranslationInProgressException.class);
        em.clear();

        assertThat(cues.findByVideo_IdOrderByIdxAsc(ID)).hasSize(2);
    }

    @Test
    void acceptsVtt() {
        seed(null, null);
        String vtt = "WEBVTT\n\n00:00:01.000 --> 00:00:02.500\nFrom <i>vtt</i>\n\n";

        service.replace(ID, vtt.getBytes(StandardCharsets.UTF_8));
        em.flush();
        em.clear();

        assertThat(cues.findByVideo_IdOrderByIdxAsc(ID)).extracting("textEn").containsExactly("From vtt");
    }

    @Test
    void rejectsGarbageAndEmptyAndKeepsOldCues() {
        seed(null, null);

        assertThatThrownBy(() -> service.replace(ID, "not a subtitle".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvalidSrtException.class);
        assertThatThrownBy(() -> service.replace(ID, new byte[0])).isInstanceOf(InvalidSrtException.class);
        assertThatThrownBy(() -> service.replace(ID, "WEBVTT\n\n".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(InvalidSrtException.class);
        assertThatThrownBy(() -> service.replace(ID, srt("00:00:01,000 --> 00:00:02,000\n   ")))
                .isInstanceOf(InvalidSrtException.class);
        em.clear();

        assertThat(cues.findByVideo_IdOrderByIdxAsc(ID)).hasSize(2);
    }

    @Test
    void rejectsOver5MbAndUnknownVideo() {
        assertThatThrownBy(() -> service.replace(ID, new byte[5 * 1024 * 1024 + 1]))
                .isInstanceOf(FileTooLargeException.class);
        assertThatThrownBy(() -> service.replace(ID, NEW_SRT)).isInstanceOf(VideoNotFoundException.class);
    }
}
