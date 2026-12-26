package com.subtitlestudio.novel;

/** A saved pair as the API returns it; {@code replace} is "" for "replace with nothing". */
public record SavedReplacementDto(long id, String find, String replace, boolean matchCase) {
}
