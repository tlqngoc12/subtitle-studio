package com.subtitlestudio.novel;

import com.subtitlestudio.profile.FieldError;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * The saved Find / Replace with pairs (spec docs/superpowers/specs/2026-12-26-export-md-and-saved-replacements-design.md).
 * The texts are never trimmed: spaces are part of what is searched for. Never logs them (they quote chapters).
 */
@Service
public class SavedReplacementService {

    private static final int MAX_LENGTH = 500;

    private final SavedReplacementRepository replacements;
    private final Clock clock;

    public SavedReplacementService(SavedReplacementRepository replacements, Clock clock) {
        this.replacements = replacements;
        this.clock = clock;
    }

    /** Newest first. */
    public List<SavedReplacementDto> list() {
        return replacements.findAllByOrderByCreatedAtDescIdDesc().stream().map(SavedReplacementService::toDto).toList();
    }

    /**
     * Saves the pair, or returns the one already stored. Not transactional on purpose: when the same pair is inserted
     * twice at once, the loser's failed insert must not spoil the transaction that then reads the winner's row.
     */
    public SavedReplacementDto save(String find, String replace, boolean matchCase) {
        String by = replace == null ? "" : replace;
        validate(find, by);
        Optional<SavedReplacement> existing = find(find, by, matchCase);
        if (existing.isPresent()) {
            return toDto(existing.get());
        }
        try {
            return toDto(replacements.saveAndFlush(
                    new SavedReplacement(find, by, matchCase, clock.instant().truncatedTo(ChronoUnit.MICROS))));
        } catch (DataIntegrityViolationException e) {
            return find(find, by, matchCase).map(SavedReplacementService::toDto).orElseThrow(() -> e);
        }
    }

    /** Deleting a pair that is already gone is not an error. */
    public void delete(long id) {
        replacements.deleteById(id);
    }

    private Optional<SavedReplacement> find(String find, String replace, boolean matchCase) {
        int flag = matchCase ? 1 : 0;
        return replace.isEmpty()
                ? replacements.findByFindTextAndReplaceTextIsNullAndMatchCase(find, flag)
                : replacements.findByFindTextAndReplaceTextAndMatchCase(find, replace, flag);
    }

    private static void validate(String find, String replace) {
        List<FieldError> errors = new ArrayList<>();
        if (find == null || find.isEmpty()) {
            errors.add(new FieldError("find", "must not be empty"));
        } else if (find.length() > MAX_LENGTH) {
            errors.add(new FieldError("find", "must be at most " + MAX_LENGTH + " characters"));
        }
        if (replace.length() > MAX_LENGTH) {
            errors.add(new FieldError("replace", "must be at most " + MAX_LENGTH + " characters"));
        }
        if (!errors.isEmpty()) {
            throw new InvalidSavedReplacementException(errors);
        }
    }

    private static SavedReplacementDto toDto(SavedReplacement r) {
        return new SavedReplacementDto(r.getId() == null ? 0 : r.getId(), r.getFindText(), r.getReplaceText(),
                r.isMatchCase());
    }
}
