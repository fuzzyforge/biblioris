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

import java.util.Map;

/**
 * Définition d'une source de données externe déclarée par configuration JSON.
 */
public record CustomSourceDefinition(
        String id,
        String name,
        boolean enabled,
        String kind,            // BOOK, MUSIC, ALL
        String priority,        // BEFORE_BUILTIN, AFTER_BUILTIN
        int rateLimitPerSecond, // 0 = illimité
        Map<String, String> headers,
        EndpointSpec barcodeLookup,
        EndpointSpec search
) {
    public record EndpointSpec(
            String url,
            String itemsPath,
            Map<String, String> fields
    ) {
        public boolean isConfigured() {
            return url != null && !url.isBlank() && fields != null && !fields.isEmpty();
        }
    }

    public boolean supportsBook() {
        return !"MUSIC".equalsIgnoreCase(kind);
    }

    public boolean supportsMusic() {
        return "MUSIC".equalsIgnoreCase(kind) || "ALL".equalsIgnoreCase(kind);
    }

    public boolean isBeforeBuiltin() {
        return "BEFORE_BUILTIN".equalsIgnoreCase(priority);
    }
}
