package com.subtitlestudio.novel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** The same pair saved twice at the same moment: the unique constraint rejects the second insert. */
class SavedReplacementRaceTest {

    private final SavedReplacementRepository repository = mock(SavedReplacementRepository.class);
    private final SavedReplacementService service = new SavedReplacementService(repository, Clock.systemUTC());

    @Test
    void returnsTheRowTheOtherRequestInserted() {
        SavedReplacement winner = new SavedReplacement("Mai", "Khoa", false, Instant.EPOCH);
        when(repository.findByFindTextAndReplaceTextAndMatchCase("Mai", "Khoa", 0))
                .thenReturn(Optional.empty(), Optional.of(winner));
        when(repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("unique"));

        assertThat(service.save("Mai", "Khoa", false).find()).isEqualTo("Mai");
    }

    @Test
    void rethrowsWhenTheFailureWasNotADuplicate() {
        when(repository.findByFindTextAndReplaceTextIsNullAndMatchCase("Mai", 0)).thenReturn(Optional.empty());
        DataIntegrityViolationException failure = new DataIntegrityViolationException("other");
        when(repository.saveAndFlush(any())).thenThrow(failure);

        assertThatThrownBy(() -> service.save("Mai", "", false)).isSameAs(failure);
    }
}
