package com.subtitlestudio.novel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({SavedReplacementService.class, SavedReplacementServiceTest.TickingClockConfig.class})
class SavedReplacementServiceTest {

    /** Every reading is one second later than the one before, so "newest first" is testable. */
    @TestConfiguration(proxyBeanMethods = false)
    static class TickingClockConfig {
        @Bean
        Clock clock() {
            return new Clock() {
                private Instant now = Instant.parse("2026-12-26T00:00:00Z");

                @Override
                public ZoneId getZone() {
                    return ZoneOffset.UTC;
                }

                @Override
                public Clock withZone(ZoneId zone) {
                    return this;
                }

                @Override
                public Instant instant() {
                    now = now.plus(Duration.ofSeconds(1));
                    return now;
                }
            };
        }
    }

    @Autowired
    private SavedReplacementService service;

    @Test
    void savesAndListsNewestFirst() {
        service.save("Mai", "Khoa", false);
        service.save("Nam", "An", true);

        assertThat(service.list()).extracting(SavedReplacementDto::find, SavedReplacementDto::replace,
                        SavedReplacementDto::matchCase)
                .containsExactly(org.assertj.core.groups.Tuple.tuple("Nam", "An", true),
                        org.assertj.core.groups.Tuple.tuple("Mai", "Khoa", false));
    }

    @Test
    void savingTheSamePairAgainReturnsTheStoredOne() {
        SavedReplacementDto first = service.save("Mai", "Khoa", false);

        assertThat(service.save("Mai", "Khoa", false)).isEqualTo(first);
        assertThat(service.list()).hasSize(1);
    }

    @Test
    void anotherReplacementOrCaseSettingIsAnotherPair() {
        service.save("Mai", "Khoa", false);
        service.save("Mai", "An", false);
        service.save("Mai", "Khoa", true);

        assertThat(service.list()).hasSize(3);
    }

    @Test
    void anEmptyReplacementComesBackAsAnEmptyStringAndIsNotDuplicated() {
        SavedReplacementDto first = service.save("Mai", "", false);

        assertThat(first.replace()).isEmpty();
        assertThat(service.save("Mai", null, false).id()).isEqualTo(first.id());
        assertThat(service.list()).singleElement().extracting(SavedReplacementDto::replace).isEqualTo("");
    }

    @Test
    void keepsWhitespaceAsTyped() {
        service.save("  ", " a ", false);
        service.save(" ", "a", false);

        assertThat(service.list()).extracting(SavedReplacementDto::find).containsExactly(" ", "  ");
        assertThat(service.list()).extracting(SavedReplacementDto::replace).containsExactly("a", " a ");
    }

    @Test
    void rejectsAnEmptyFindAndTooLongValues() {
        assertThatThrownBy(() -> service.save("", "x", false)).isInstanceOf(InvalidSavedReplacementException.class);
        assertThatThrownBy(() -> service.save(null, "x", false)).isInstanceOf(InvalidSavedReplacementException.class);
        assertThatThrownBy(() -> service.save("x".repeat(501), "x", false))
                .isInstanceOf(InvalidSavedReplacementException.class);
        assertThatThrownBy(() -> service.save("x", "x".repeat(501), false))
                .isInstanceOf(InvalidSavedReplacementException.class);
        assertThat(service.list()).isEmpty();

        service.save("x".repeat(500), "y".repeat(500), false);
        assertThat(service.list()).hasSize(1);
    }

    @Test
    void deletesAndIgnoresAnUnknownId() {
        long id = service.save("Mai", "Khoa", false).id();

        service.delete(id);
        service.delete(id);
        service.delete(999_999L);

        assertThat(service.list()).isEmpty();
    }
}
