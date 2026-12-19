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

import io.fuzzyforge.katalog.model.Book;
import io.fuzzyforge.katalog.model.MediaType;
import io.yupiik.fusion.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Extracteur léger de chemins pointés (ex. {@code data.items}, {@code authors[0].name})
 * et interpolateur de variables d'environnement {@code ${VAR}} sans dépendance externe.
 */
public final class JsonPathExtractor {

    private static final Pattern ENV_PATTERN = Pattern.compile("\\$\\{([A-Za-z0-9_]+)}");
    private static final Pattern YEAR_PATTERN = Pattern.compile("(18|19|20)\\d{2}");

    private JsonPathExtractor() {
    }

    public static String interpolateEnv(final String template) {
        return interpolateEnv(template, System::getenv);
    }

    public static String interpolateEnv(final String template, final Function<String, String> envResolver) {
        if (template == null || !template.contains("${")) {
            return template;
        }
        final var matcher = ENV_PATTERN.matcher(template);
        final var sb = new StringBuilder();
        while (matcher.find()) {
            final var varName = matcher.group(1);
            final var value = envResolver.apply(varName);
            matcher.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(value != null ? value : ""));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    public static Object extract(final Object root, final String path) {
        if (root == null || path == null || path.isBlank()) {
            return root;
        }
        Object current = root;
        for (final var segment : path.trim().split("\\.")) {
            if (current == null) {
                return null;
            }
            final int bracketIdx = segment.indexOf('[');
            if (bracketIdx >= 0 && segment.endsWith("]")) {
                final var key = segment.substring(0, bracketIdx);
                final var indexStr = segment.substring(bracketIdx + 1, segment.length() - 1);
                if (!key.isEmpty()) {
                    current = current instanceof Map<?, ?> map ? map.get(key) : null;
                }
                if (current instanceof List<?> list) {
                    try {
                        final int idx = Integer.parseInt(indexStr);
                        current = idx >= 0 && idx < list.size() ? list.get(idx) : null;
                    } catch (final NumberFormatException e) {
                        return null;
                    }
                } else {
                    return null;
                }
            } else {
                current = current instanceof Map<?, ?> map ? map.get(segment) : null;
            }
        }
        return current;
    }

    public static String extractString(final Object root, final String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        final var val = extract(root, path);
        if (val == null) {
            return null;
        }
        if (val instanceof String s) {
            return s.isBlank() ? null : s.trim();
        }
        if (val instanceof Number || val instanceof Boolean) {
            return String.valueOf(val);
        }
        if (val instanceof List<?> list) {
            final var parts = new ArrayList<String>();
            for (final var item : list) {
                if (item instanceof String s && !s.isBlank()) {
                    parts.add(s.trim());
                } else if (item instanceof Map<?, ?> map) {
                    final var name = map.get("name");
                    if (name != null && !String.valueOf(name).isBlank()) {
                        parts.add(String.valueOf(name).trim());
                    }
                }
            }
            return parts.isEmpty() ? null : String.join(", ", parts);
        }
        return null;
    }

    public static List<Book> parseBooks(
            final String json,
            final CustomSourceDefinition source,
            final CustomSourceDefinition.EndpointSpec spec,
            final String fallbackBarcode,
            final MediaType requestedType,
            final JsonMapper jsonMapper) {
        if (json == null || json.isBlank() || spec == null || !spec.isConfigured()) {
            return List.of();
        }
        try {
            final var root = jsonMapper.fromString(Object.class, json);
            final var itemsObj = spec.itemsPath() != null && !spec.itemsPath().isBlank()
                    ? extract(root, spec.itemsPath())
                    : root;

            final List<Object> items = new ArrayList<>();
            if (itemsObj instanceof List<?> list) {
                items.addAll(list);
            } else if (itemsObj instanceof Map<?, ?>) {
                items.add(itemsObj);
            }
            if (items.isEmpty()) {
                return List.of();
            }

            final var fields = spec.fields();
            final var result = new ArrayList<Book>();
            for (final var item : items) {
                final var title = extractString(item, fields.get("title"));
                if (title == null || title.isBlank()) {
                    continue;
                }
                final var rawIsbn = extractString(item, fields.get("isbn"));
                final var isbn = rawIsbn != null && !rawIsbn.isBlank()
                        ? MediaParsers.normalizeBarcode(rawIsbn)
                        : (fallbackBarcode != null && !fallbackBarcode.isBlank()
                        ? fallbackBarcode
                        : source.id().toUpperCase() + "-" + Math.abs(title.hashCode()));
                final var author = extractString(item, fields.get("author"));
                final var publisher = extractString(item, fields.get("publisher"));
                final var coverRaw = extractString(item, fields.get("coverUrl"));
                final var coverUrl = coverRaw != null && coverRaw.startsWith("http://")
                        ? "https://" + coverRaw.substring("http://".length())
                        : coverRaw;
                final var yearStr = extractString(item, fields.get("year"));
                final int year = extractYear(yearStr);
                final var series = extractString(item, fields.get("series"));
                final var volume = extractString(item, fields.get("volume"));
                final var summary = extractString(item, fields.get("summary"));
                final var tags = extractString(item, fields.get("tags"));
                final var typeRaw = extractString(item, fields.get("type"));
                final var parsedType = MediaType.fromStringOrNull(typeRaw);
                final var finalType = requestedType != null
                        ? requestedType
                        : (parsedType != null ? parsedType : ("MUSIC".equalsIgnoreCase(source.kind()) ? MediaType.CD : MediaType.BOOK));

                result.add(new Book(
                        UUID.randomUUID().toString(),
                        isbn,
                        title,
                        author != null ? author : "Inconnu",
                        publisher,
                        coverUrl,
                        finalType.name(),
                        year,
                        series,
                        volume,
                        source.id(),
                        summary != null && summary.length() > 900 ? summary.substring(0, 899) + "…" : summary,
                        tags));
            }
            return result;
        } catch (final Exception e) {
            return List.of();
        }
    }

    private static int extractYear(final String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }
        final var matcher = YEAR_PATTERN.matcher(raw);
        if (matcher.find()) {
            try {
                return Integer.parseInt(matcher.group());
            } catch (final NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }
}
