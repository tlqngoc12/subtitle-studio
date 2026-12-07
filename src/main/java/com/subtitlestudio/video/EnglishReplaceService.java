package com.subtitlestudio.video;

import com.subtitlestudio.subtitle.CaptionNormalizer;
import com.subtitlestudio.subtitle.Cue;
import com.subtitlestudio.subtitle.InvalidSrtException;
import com.subtitlestudio.subtitle.RawCue;
import com.subtitlestudio.subtitle.SourceType;
import com.subtitlestudio.subtitle.SrtEntry;
import com.subtitlestudio.subtitle.SrtParser;
import com.subtitlestudio.subtitle.SrtWriter;
import com.subtitlestudio.subtitle.VttParseException;
import com.subtitlestudio.subtitle.VttParser;
import com.subtitlestudio.translate.PartialTranslationStore;
import com.subtitlestudio.translate.TranslationInProgressException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Replaces the English cues of a video with a user-supplied .srt or .vtt file (a better file than YouTube's
 * auto-captions). Everything translated from the old English becomes invalid and is removed.
 *
 * <p>The user's own Vietsub ({@code vi_manual}) is independent: it has its own timings in {@code vi_cue} and never
 * refers to English cue indexes, so it is kept. An AUTO Vietsub (Gemini) is deleted with its file.
 * Subtitle text is never logged.
 */
@Service
public class EnglishReplaceService {

    static final int MAX_FILE_BYTES = VietsubService.MAX_SRT_BYTES;
    static final int MAX_TEXT_LENGTH = 1000; // cue.text_en column

    private final SrtParser srtParser;
    private final VttParser vttParser;
    private final CaptionNormalizer normalizer;
    private final SrtWriter srtWriter;
    private final VideoRepository videos;
    private final CueRepository cues;
    private final ViCueRepository viCues;
    private final TransactionTemplate tx;
    private final SubtitleFileStore files;
    private final PartialTranslationStore partials;
    private final ApplicationEventPublisher events;

    public EnglishReplaceService(SrtParser srtParser, VttParser vttParser, CaptionNormalizer normalizer,
                                 SrtWriter srtWriter, VideoRepository videos, CueRepository cues,
                                 ViCueRepository viCues, TransactionTemplate tx, SubtitleFileStore files,
                                 PartialTranslationStore partials, ApplicationEventPublisher events) {
        this.srtParser = srtParser;
        this.vttParser = vttParser;
        this.normalizer = normalizer;
        this.srtWriter = srtWriter;
        this.videos = videos;
        this.cues = cues;
        this.viCues = viCues;
        this.tx = tx;
        this.files = files;
        this.partials = partials;
        this.events = events;
    }

    /**
     * @throws FileTooLargeException over 5 MB
     * @throws InvalidSrtException unreadable file or no cues (400)
     * @throws TranslationInProgressException while Gemini translates this video (409)
     */
    public Video replace(String id, byte[] file) {
        if (file.length > MAX_FILE_BYTES) {
            throw new FileTooLargeException();
        }
        List<Cue> parsed = parse(file); // before touching anything
        if (!videos.existsById(id)) {
            throw new VideoNotFoundException(id);
        }
        Video saved = tx.execute(status -> {
            Video video = videos.findForUpdate(id).orElseThrow(() -> new VideoNotFoundException(id));
            if (video.getTranslationStatus() == TranslationStatus.TRANSLATING) {
                throw new TranslationInProgressException(id);
            }
            boolean hadAuto = video.getViSource() == ViSource.AUTO;
            if (hadAuto) {
                events.publishEvent(new VideoRemovalEvent(id)); // playlists hold only videos with Vietsub
                viCues.deleteByVideoId(id);
            }
            cues.deleteByVideoId(id); // clears the persistence context, so load the video afterwards
            Video managed = videos.findById(id).orElseThrow(() -> new VideoNotFoundException(id));
            List<CueEntity> entities = new ArrayList<>(parsed.size());
            for (int i = 0; i < parsed.size(); i++) {
                Cue c = parsed.get(i);
                entities.add(new CueEntity(managed, i, c.startMs(), c.endMs(), c.text()));
            }
            cues.saveAll(entities);
            managed.englishReplaced(parsed.size());
            if (hadAuto) {
                managed.clearVietsub();
            }
            return managed;
        });
        files.writeEnglish(id, srtWriter.toBytes(parsed, false));
        files.deleteVi(id, ViSource.AUTO);
        partials.delete(id);
        return saved;
    }

    private List<Cue> parse(byte[] file) {
        String head = new String(file, 0, Math.min(file.length, 16), StandardCharsets.UTF_8);
        boolean vtt = head.stripLeading().replace("﻿", "").startsWith("WEBVTT");
        List<Cue> result = vtt ? parseVtt(file) : parseSrt(file);
        if (result.isEmpty()) {
            throw new InvalidSrtException("No subtitle text found");
        }
        return result;
    }

    private List<Cue> parseVtt(byte[] file) {
        List<RawCue> raw;
        try {
            raw = vttParser.parse(new String(file, StandardCharsets.UTF_8));
        } catch (VttParseException e) {
            throw new InvalidSrtException("Not a readable .vtt file");
        }
        List<Cue> cleaned = normalizer.normalize(raw, SourceType.MANUAL).stream()
                .filter(c -> !c.text().isBlank())
                .map(EnglishReplaceService::nfc)
                .toList();
        checkLength(cleaned);
        return cleaned;
    }

    private List<Cue> parseSrt(byte[] file) {
        List<Cue> out = new ArrayList<>();
        for (SrtEntry e : srtParser.parse(file).entries()) {
            if (e.text().isBlank() || e.endMs() <= e.startMs()) {
                continue;
            }
            out.add(nfc(new Cue(e.startMs(), e.endMs(), e.text())));
        }
        checkLength(out);
        out.sort(Comparator.comparingLong(Cue::startMs));
        return out;
    }

    private static Cue nfc(Cue c) {
        return new Cue(c.startMs(), c.endMs(), Normalizer.normalize(c.text(), Normalizer.Form.NFC));
    }

    private static void checkLength(List<Cue> cues) {
        for (int i = 0; i < cues.size(); i++) {
            if (cues.get(i).text().length() > MAX_TEXT_LENGTH) {
                throw new InvalidSrtException(
                        "Subtitle " + (i + 1) + " is longer than " + MAX_TEXT_LENGTH + " characters");
            }
        }
    }
}
