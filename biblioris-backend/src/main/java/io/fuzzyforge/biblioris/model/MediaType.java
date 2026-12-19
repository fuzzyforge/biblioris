package io.fuzzyforge.biblioris.model;

import java.util.Locale;

public enum MediaType {
    BOOK,
    BD,
    COMICS,
    CD,
    VINYL;

    public boolean isMusic() {
        return this == CD || this == VINYL;
    }

    public static MediaType fromStringOrNull(final String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return MediaType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (final IllegalArgumentException e) {
            return null;
        }
    }
}
