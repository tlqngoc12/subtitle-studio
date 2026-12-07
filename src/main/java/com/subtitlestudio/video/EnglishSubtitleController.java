package com.subtitlestudio.video;

import com.subtitlestudio.config.GeminiSettings;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** "Replace English subtitles": swaps a video's English cues for an uploaded .srt or .vtt. */
@RestController
public class EnglishSubtitleController {

    private final EnglishReplaceService service;
    private final GeminiSettings gemini;
    private final SubtitleFileStore files;

    public EnglishSubtitleController(EnglishReplaceService service, GeminiSettings gemini, SubtitleFileStore files) {
        this.service = service;
        this.gemini = gemini;
        this.files = files;
    }

    @PostMapping(path = "/api/videos/{id}/english", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public VideoDto replace(@PathVariable String id, @RequestPart("file") MultipartFile file) throws IOException {
        Video video = service.replace(id, file.getBytes());
        return VideoDto.from(video, null, null, gemini.current().model(), files.hasViManual(id));
    }
}
