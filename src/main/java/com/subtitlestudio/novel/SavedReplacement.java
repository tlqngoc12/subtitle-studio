package com.subtitlestudio.novel;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.Instant;

/** A Find / Replace with pair kept from the chapter page, shared by every novel. */
@Entity
@Table(name = "t_saved_replacement")
public class SavedReplacement {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "t_saved_replacement_seq")
    @SequenceGenerator(name = "t_saved_replacement_seq", sequenceName = "t_saved_replacement_seq", allocationSize = 50)
    private Long id;

    @Column(name = "find_text", length = 500, nullable = false)
    private String findText;

    /** Null for "replace with nothing": Oracle has no empty string. */
    @Column(name = "replace_text", length = 500)
    private String replaceText;

    /** 0 or 1 (a plain number column keeps Oracle and H2 identical). */
    @Column(name = "match_case", nullable = false)
    private int matchCase;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SavedReplacement() {
    }

    public SavedReplacement(String findText, String replaceText, boolean matchCase, Instant createdAt) {
        this.findText = findText;
        this.replaceText = replaceText == null || replaceText.isEmpty() ? null : replaceText;
        this.matchCase = matchCase ? 1 : 0;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public String getFindText() {
        return findText;
    }

    /** Never null. */
    public String getReplaceText() {
        return replaceText == null ? "" : replaceText;
    }

    public boolean isMatchCase() {
        return matchCase == 1;
    }
}
