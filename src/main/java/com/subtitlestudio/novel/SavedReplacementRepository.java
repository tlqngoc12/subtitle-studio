package com.subtitlestudio.novel;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SavedReplacementRepository extends JpaRepository<SavedReplacement, Long> {

    List<SavedReplacement> findAllByOrderByCreatedAtDescIdDesc();

    Optional<SavedReplacement> findByFindTextAndReplaceTextAndMatchCase(String findText, String replaceText,
                                                                        int matchCase);

    /** The lookup for "replace with nothing", which is stored as NULL. */
    Optional<SavedReplacement> findByFindTextAndReplaceTextIsNullAndMatchCase(String findText, int matchCase);
}
