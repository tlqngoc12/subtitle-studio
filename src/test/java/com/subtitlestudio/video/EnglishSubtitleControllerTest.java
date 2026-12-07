package com.subtitlestudio.video;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.subtitlestudio.subtitle.InvalidSrtException;
import com.subtitlestudio.subtitle.SourceType;
import com.subtitlestudio.translate.TranslationInProgressException;
import com.subtitlestudio.web.ApiExceptionHandler;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(EnglishSubtitleController.class)
@Import({ApiExceptionHandler.class, com.subtitlestudio.config.MainModelTestConfig.class})
class EnglishSubtitleControllerTest {

    private static final String ID = "dQw4w9WgXcQ";
    private static final byte[] SRT = "1\n00:00:01,000 --> 00:00:02,000\nHi\n".getBytes();

    @Autowired private MockMvc mvc;
    @MockitoBean private EnglishReplaceService service;
    @MockitoBean private SubtitleFileStore files;

    private ResultActions post() throws Exception {
        return mvc.perform(multipart("/api/videos/" + ID + "/english")
                .file(new MockMultipartFile("file", "en.srt", "application/x-subrip", SRT)));
    }

    @Test
    void returnsUpdatedVideo() throws Exception {
        Video v = new Video(ID);
        v.update("T", "C", 60, "en", SourceType.MANUAL, 1, Instant.parse("2026-12-07T10:00:00Z"));
        when(service.replace(ID, SRT)).thenReturn(v);

        post().andExpect(status().isOk()).andExpect(jsonPath("$.cueCount").value(1));

        verify(service).replace(ID, SRT);
    }

    @Test
    void translationRunningReturns409() throws Exception {
        when(service.replace(ID, SRT)).thenThrow(new TranslationInProgressException(ID));

        post().andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TRANSLATION_IN_PROGRESS"));
    }

    @Test
    void badFileReturns400() throws Exception {
        when(service.replace(ID, SRT)).thenThrow(new InvalidSrtException("No subtitle text found"));

        post().andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_SRT"));
    }

    @Test
    void tooLargeReturns413() throws Exception {
        when(service.replace(ID, SRT)).thenThrow(new FileTooLargeException());

        post().andExpect(status().isPayloadTooLarge());
    }

    @Test
    void unknownVideoReturns404() throws Exception {
        when(service.replace(ID, SRT)).thenThrow(new VideoNotFoundException(ID));

        post().andExpect(status().isNotFound());
    }
}
