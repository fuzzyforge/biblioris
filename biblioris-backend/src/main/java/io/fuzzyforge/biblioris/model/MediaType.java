/*
 * Copyright 2026 FuzzyForge
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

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
