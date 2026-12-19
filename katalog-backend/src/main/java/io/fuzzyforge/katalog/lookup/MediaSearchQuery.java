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

package io.fuzzyforge.katalog.lookup;

import io.fuzzyforge.katalog.model.MediaType;

public record MediaSearchQuery(
        String query,
        String author,
        Integer year,
        String genre,
        MediaType type,
        int limit
) {
    public boolean isEmpty() {
        return isBlank(query) && isBlank(author) && isBlank(genre) && year == null;
    }

    public int clampedLimit() {
        return Math.max(1, Math.min(limit <= 0 ? 12 : limit, 20));
    }

    private static boolean isBlank(final String s) {
        return s == null || s.isBlank();
    }
}
