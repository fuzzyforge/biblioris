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

import io.yupiik.fusion.json.JsonMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Charge la liste des sources de données custom depuis le fichier JSON configuré.
 */
public final class CustomSourceLoader {

    private static final Logger log = Logger.getLogger(CustomSourceLoader.class.getName());

    private CustomSourceLoader() {
    }

    @SuppressWarnings("unchecked")
    public static List<CustomSourceDefinition> load(final String filePath, final JsonMapper jsonMapper) {
        if (filePath == null || filePath.isBlank()) {
            return List.of();
        }
        final var path = Path.of(filePath.trim());
        if (!Files.isRegularFile(path)) {
            log.warning("Fichier de sources custom introuvable (ignoré) : " + path);
            return List.of();
        }
        try {
            final var content = Files.readString(path);
            final var parsed = jsonMapper.fromString(Object.class, content);
            if (!(parsed instanceof List<?> list)) {
                log.warning("Le fichier de sources custom doit contenir un tableau JSON : " + path);
                return List.of();
            }
            final var result = new ArrayList<CustomSourceDefinition>();
            for (final var item : list) {
                if (!(item instanceof Map<?, ?> rawMap)) {
                    continue;
                }
                final var map = (Map<String, Object>) rawMap;
                final var id = asString(map.get("id"));
                if (id == null || id.isBlank()) {
                    continue;
                }
                final var enabled = !(map.get("enabled") instanceof Boolean b) || b;
                if (!enabled) {
                    continue;
                }
                final var name = asString(map.get("name"));
                final var kind = asString(map.get("kind"));
                final var priority = asString(map.get("priority"));
                final int rate = map.get("rateLimitPerSecond") instanceof Number n ? n.intValue() : 0;
                final var headers = asStringMap(map.get("headers"));
                final var lookupSpec = parseEndpointSpec(map.get("barcodeLookup"));
                final var searchSpec = parseEndpointSpec(map.get("search"));
                if ((lookupSpec == null || !lookupSpec.isConfigured())
                        && (searchSpec == null || !searchSpec.isConfigured())) {
                    continue;
                }
                result.add(new CustomSourceDefinition(
                        id.trim(),
                        name != null && !name.isBlank() ? name.trim() : id.trim(),
                        true,
                        kind != null && !kind.isBlank() ? kind.trim().toUpperCase() : "BOOK",
                        priority != null && !priority.isBlank() ? priority.trim().toUpperCase() : "AFTER_BUILTIN",
                        Math.max(0, rate),
                        headers,
                        lookupSpec,
                        searchSpec));
            }
            log.info("Sources custom chargées depuis " + path + " : " + result.size());
            return List.copyOf(result);
        } catch (final Exception e) {
            log.log(Level.WARNING, "Impossible de charger le fichier de sources custom : " + path, e);
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private static CustomSourceDefinition.EndpointSpec parseEndpointSpec(final Object raw) {
        if (!(raw instanceof Map<?, ?> rawMap)) {
            return null;
        }
        final var map = (Map<String, Object>) rawMap;
        return new CustomSourceDefinition.EndpointSpec(
                asString(map.get("url")),
                asString(map.get("itemsPath")),
                asStringMap(map.get("fields")));
    }

    private static Map<String, String> asStringMap(final Object raw) {
        if (!(raw instanceof Map<?, ?> map)) {
            return Map.of();
        }
        final var out = new LinkedHashMap<String, String>();
        for (final var entry : map.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                out.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
            }
        }
        return Map.copyOf(out);
    }

    private static String asString(final Object val) {
        return val != null ? String.valueOf(val) : null;
    }
}
