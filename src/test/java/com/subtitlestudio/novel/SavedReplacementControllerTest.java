package com.subtitlestudio.novel;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.subtitlestudio.profile.FieldError;
import com.subtitlestudio.web.ApiExceptionHandler;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SavedReplacementController.class)
@Import(ApiExceptionHandler.class)
class SavedReplacementControllerTest {

    private static final String BODY = "{\"find\":\" Mai \",\"replace\":\"\",\"matchCase\":true}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private SavedReplacementService service;

    @Test
    void lists() throws Exception {
        when(service.list()).thenReturn(List.of(new SavedReplacementDto(3L, "Mai", "", true)));

        mvc.perform(get("/api/saved-replacements")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].find").value("Mai"))
                .andExpect(jsonPath("$[0].replace").value(""))
                .andExpect(jsonPath("$[0].matchCase").value(true));
    }

    @Test
    void savesWithoutTrimming() throws Exception {
        when(service.save(" Mai ", "", true)).thenReturn(new SavedReplacementDto(3L, " Mai ", "", true));

        mvc.perform(post("/api/saved-replacements").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(jsonPath("$.find").value(" Mai "));
    }

    @Test
    void invalidIsA400() throws Exception {
        when(service.save("", "x", false)).thenThrow(
                new InvalidSavedReplacementException(List.of(new FieldError("find", "must not be empty"))));

        mvc.perform(post("/api/saved-replacements").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"find\":\"\",\"replace\":\"x\",\"matchCase\":false}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SAVED_REPLACEMENT"))
                .andExpect(jsonPath("$.errors[0].field").value("find"));
    }

    @Test
    void deletes() throws Exception {
        mvc.perform(delete("/api/saved-replacements/3")).andExpect(status().isNoContent());

        verify(service).delete(3);
    }
}
