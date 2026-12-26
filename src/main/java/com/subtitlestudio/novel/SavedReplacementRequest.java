package com.subtitlestudio.novel;

public record SavedReplacementRequest(String find, String replace, boolean matchCase) {
}
