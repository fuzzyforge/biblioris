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
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class MediaParsers {

    private static final Pattern YEAR_PATTERN = Pattern.compile(".*?(\\d{4}).*");
    private static final Pattern ARK_PATTERN = Pattern.compile("(ark:/12148/[a-zA-Z0-9]+)");

    private MediaParsers() {
    }

    public static String normalizeBarcode(final String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("[\\s-]+", "").trim();
    }

    public static boolean isIsbn(final String normalized) {
        if (normalized.length() == 13 && (normalized.startsWith("978") || normalized.startsWith("979"))) {
            return normalized.chars().allMatch(Character::isDigit);
        }
        if (normalized.length() == 10) {
            for (int i = 0; i < 9; i++) {
                if (!Character.isDigit(normalized.charAt(i))) {
                    return false;
                }
            }
            final char last = normalized.charAt(9);
            return Character.isDigit(last) || last == 'X' || last == 'x';
        }
        return false;
    }

    public static Book parseBnfSru(
            final String barcode, final String xml, final MediaType requestedType, final String bnfBaseUrl) {
        if (xml == null || xml.isBlank()) {
            return null;
        }
        try {
            final var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);

            final Document doc = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
            final var titles = textValues(doc, "title");
            if (titles.isEmpty()) {
                return null;
            }
            final var rawTitle = titles.get(0);
            final var title = rawTitle.contains(" / ") ? rawTitle.substring(0, rawTitle.indexOf(" / ")).trim() : rawTitle;

            final var creators = textValues(doc, "creator");
            final var author = creators.isEmpty() ? "Inconnu" : String.join(", ", creators);

            final var publishers = textValues(doc, "publisher");
            final var publisher = publishers.isEmpty() ? null : publishers.get(0);

            final var dates = textValues(doc, "date");
            final int year = dates.isEmpty() ? 0 : extractYear(dates.get(0));

            String coverUrl = null;
            for (final String id : textValues(doc, "identifier")) {
                final var m = ARK_PATTERN.matcher(id);
                if (m.find()) {
                    coverUrl = stripTrailingSlash(bnfBaseUrl)
                            + "/couverture?appName=NE&appVersion=1&ark=" + m.group(1);
                    break;
                }
            }

            final var subjects = textValues(doc, "subject");
            final var types = textValues(doc, "type");
            final var detectedType = requestedType != null
                    ? requestedType
                    : detectBookMediaType(subjects, types, title);

            return new Book(
                    UUID.randomUUID().toString(),
                    barcode,
                    title,
                    author,
                    publisher,
                    coverUrl,
                    detectedType.name(),
                    year,
                    null,
                    null,
                    "bnf");
        } catch (final Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static Book parseOpenLibrary(
            final String barcode, final String json, final MediaType requestedType, final JsonMapper jsonMapper) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, json);
            final var bookData = (Map<String, Object>) root.get("ISBN:" + barcode);
            if (bookData == null) {
                return null;
            }
            final var title = (String) bookData.get("title");
            if (title == null || title.isBlank()) {
                return null;
            }
            final var publishDate = (String) bookData.getOrDefault("publish_date", "0");

            final var authors = (List<Map<String, Object>>) bookData.get("authors");
            final var authorNames = new ArrayList<String>();
            if (authors != null) {
                for (final var a : authors) {
                    final var name = (String) a.get("name");
                    if (name != null && !name.isBlank()) {
                        authorNames.add(name);
                    }
                }
            }
            final var author = authorNames.isEmpty() ? "Inconnu" : String.join(", ", authorNames);

            final var publishers = (List<Map<String, Object>>) bookData.get("publishers");
            final var publisher = publishers != null && !publishers.isEmpty()
                    ? (String) publishers.get(0).get("name")
                    : null;

            final var cover = (Map<String, Object>) bookData.get("cover");
            final var coverUrl = cover != null ? (String) cover.get("medium") : null;

            final var subjects = new ArrayList<String>();
            final var rawSubjects = (List<Map<String, Object>>) bookData.get("subjects");
            if (rawSubjects != null) {
                for (final var s : rawSubjects) {
                    final var name = (String) s.get("name");
                    if (name != null) {
                        subjects.add(name);
                    }
                }
            }
            final var detectedType = requestedType != null
                    ? requestedType
                    : detectBookMediaType(subjects, List.of(), title);

            return new Book(
                    UUID.randomUUID().toString(),
                    barcode,
                    title,
                    author,
                    publisher,
                    coverUrl,
                    detectedType.name(),
                    extractYear(publishDate),
                    null,
                    null,
                    "openlibrary");
        } catch (final Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static Book parseGoogleBooks(
            final String barcode, final String json, final MediaType requestedType, final JsonMapper jsonMapper) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, json);
            final var items = (List<Map<String, Object>>) root.get("items");
            if (items == null || items.isEmpty()) {
                return null;
            }
            final var info = (Map<String, Object>) items.get(0).get("volumeInfo");
            if (info == null) {
                return null;
            }
            final var title = (String) info.get("title");
            if (title == null || title.isBlank()) {
                return null;
            }
            final var authors = (List<Object>) info.get("authors");
            final var author = authors != null && !authors.isEmpty()
                    ? authors.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(", "))
                    : "Inconnu";
            final var publisher = (String) info.get("publisher");
            final var imageLinks = (Map<String, Object>) info.get("imageLinks");
            final var thumbnail = imageLinks != null ? (String) imageLinks.get("thumbnail") : null;
            final var coverUrl = thumbnail != null ? thumbnail.replace("http://", "https://") : null;
            final int year = extractYear((String) info.get("publishedDate"));

            final var categories = (List<Object>) info.get("categories");
            final var categoryStrings = categories != null
                    ? categories.stream().map(String::valueOf).toList()
                    : List.<String>of();
            final var type = requestedType != null
                    ? requestedType
                    : detectBookMediaType(categoryStrings, List.of(), title);

            return new Book(
                    UUID.randomUUID().toString(),
                    barcode,
                    title,
                    author,
                    publisher,
                    coverUrl,
                    type.name(),
                    year,
                    null,
                    null,
                    "google-books");
        } catch (final Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static Book parseMusicBrainz(
            final String barcode, final String json, final MediaType requestedType,
            final String coverArtBaseUrl, final JsonMapper jsonMapper) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, json);
            final var releases = (List<Map<String, Object>>) root.get("releases");
            if (releases == null || releases.isEmpty()) {
                return null;
            }
            final var release = releases.get(0);
            final var title = (String) release.get("title");
            if (title == null || title.isBlank()) {
                return null;
            }
            final var mbid = (String) release.get("id");

            final var artistNames = new ArrayList<String>();
            final var credits = (List<Map<String, Object>>) release.get("artist-credit");
            if (credits != null) {
                for (final var credit : credits) {
                    final var name = (String) credit.get("name");
                    if (name != null && !name.isBlank()) {
                        artistNames.add(name);
                    }
                }
            }
            final var artist = artistNames.isEmpty() ? "Inconnu" : String.join(", ", artistNames);

            String label = null;
            final var labelInfos = (List<Map<String, Object>>) release.get("label-info");
            if (labelInfos != null && !labelInfos.isEmpty()) {
                final var labelObj = (Map<String, Object>) labelInfos.get(0).get("label");
                if (labelObj != null) {
                    label = (String) labelObj.get("name");
                }
            }

            final var date = (String) release.get("date");
            final int year = extractYear(date);

            MediaType detectedType = requestedType;
            if (detectedType == null) {
                detectedType = MediaType.CD;
                final var mediaList = (List<Map<String, Object>>) release.get("media");
                if (mediaList != null) {
                    for (final var m : mediaList) {
                        final var fmt = (String) m.get("format");
                        if (fmt != null && fmt.toLowerCase(Locale.ROOT).contains("vinyl")) {
                            detectedType = MediaType.VINYL;
                            break;
                        }
                    }
                }
            }

            String coverUrl = null;
            final var caa = (Map<String, Object>) release.get("cover-art-archive");
            if (mbid != null && caa != null && Boolean.TRUE.equals(caa.get("front"))) {
                coverUrl = stripTrailingSlash(coverArtBaseUrl) + "/release/" + mbid + "/front-250";
            }

            return new Book(
                    UUID.randomUUID().toString(),
                    barcode,
                    title,
                    artist,
                    label,
                    coverUrl,
                    detectedType.name(),
                    year,
                    null,
                    null,
                    "musicbrainz");
        } catch (final Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static Book parseDiscogs(
            final String barcode, final String json, final MediaType requestedType, final JsonMapper jsonMapper) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, json);
            final var results = (List<Map<String, Object>>) root.get("results");
            if (results == null || results.isEmpty()) {
                return null;
            }
            final var first = results.get(0);
            final var fullTitle = (String) first.get("title");
            if (fullTitle == null || fullTitle.isBlank()) {
                return null;
            }
            final String artist;
            final String title;
            final int sep = fullTitle.indexOf(" - ");
            if (sep > 0) {
                artist = fullTitle.substring(0, sep).trim();
                title = fullTitle.substring(sep + 3).trim();
            } else {
                artist = "Inconnu";
                title = fullTitle.trim();
            }

            final var labels = (List<Object>) first.get("label");
            final var label = labels != null && !labels.isEmpty() ? String.valueOf(labels.get(0)) : null;

            final var yearObj = first.get("year");
            final int year = yearObj != null ? extractYear(String.valueOf(yearObj)) : 0;

            MediaType detectedType = requestedType;
            if (detectedType == null) {
                detectedType = MediaType.CD;
                final var formats = (List<Object>) first.get("format");
                if (formats != null) {
                    for (final var f : formats) {
                        if (String.valueOf(f).toLowerCase(Locale.ROOT).contains("vinyl")) {
                            detectedType = MediaType.VINYL;
                            break;
                        }
                    }
                }
            }

            final var coverUrl = (String) first.get("cover_image");

            return new Book(
                    UUID.randomUUID().toString(),
                    barcode,
                    title,
                    artist,
                    label,
                    coverUrl,
                    detectedType.name(),
                    year,
                    null,
                    null,
                    "discogs");
        } catch (final Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public static List<Book> parseGoogleBooksSearch(
            final String json, final MediaType requestedType, final JsonMapper jsonMapper) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, json);
            final var items = (List<Map<String, Object>>) root.get("items");
            if (items == null || items.isEmpty()) {
                return List.of();
            }
            final var out = new ArrayList<Book>();
            for (final var item : items) {
                final var volumeId = String.valueOf(item.getOrDefault("id", ""));
                final var info = (Map<String, Object>) item.get("volumeInfo");
                if (info == null) {
                    continue;
                }
                final var title = (String) info.get("title");
                if (title == null || title.isBlank()) {
                    continue;
                }
                final var authors = (List<Object>) info.get("authors");
                final var author = authors != null && !authors.isEmpty()
                        ? String.join(", ", authors.stream().map(String::valueOf).toList())
                        : "Inconnu";
                final var publisher = (String) info.get("publisher");
                final int year = extractYear((String) info.get("publishedDate"));
                final var imageLinks = (Map<String, Object>) info.get("imageLinks");
                String coverUrl = imageLinks != null ? (String) imageLinks.get("thumbnail") : null;
                if (coverUrl != null && coverUrl.startsWith("http://")) {
                    coverUrl = "https://" + coverUrl.substring(7);
                }

                String isbn = null;
                final var ids = (List<Map<String, Object>>) info.get("industryIdentifiers");
                if (ids != null) {
                    for (final var idObj : ids) {
                        final var idType = String.valueOf(idObj.getOrDefault("type", ""));
                        final var idVal = normalizeBarcode(String.valueOf(idObj.getOrDefault("identifier", "")));
                        if ("ISBN_13".equals(idType) && !idVal.isBlank()) {
                            isbn = idVal;
                            break;
                        }
                        if ("ISBN_10".equals(idType) && isbn == null && !idVal.isBlank()) {
                            isbn = idVal;
                        }
                    }
                }
                if (isbn == null || isbn.isBlank()) {
                    isbn = "GB" + volumeId.replaceAll("[^0-9A-Za-z]", "");
                    if (isbn.length() > 30) {
                        isbn = isbn.substring(0, 30);
                    }
                }

                final var categoriesRaw = (List<Object>) info.get("categories");
                final var categories = categoriesRaw != null
                        ? categoriesRaw.stream().map(String::valueOf).toList()
                        : List.<String>of();
                final var detectedType = requestedType != null
                        ? requestedType
                        : detectBookMediaType(categories, List.of(), title);
                final var tags = formatTags(categories);
                final var summary = truncateSummary((String) info.get("description"));

                out.add(new Book(
                        null,
                        isbn,
                        title.trim(),
                        author,
                        publisher,
                        coverUrl,
                        detectedType.name(),
                        year,
                        null,
                        null,
                        "googlebooks",
                        summary,
                        tags));
            }
            return out;
        } catch (final Exception e) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    public static List<Book> parseOpenLibrarySearch(
            final String json, final MediaType requestedType, final JsonMapper jsonMapper) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, json);
            final var docs = (List<Map<String, Object>>) root.get("docs");
            if (docs == null || docs.isEmpty()) {
                return List.of();
            }
            final var out = new ArrayList<Book>();
            for (final var doc : docs) {
                final var title = (String) doc.get("title");
                if (title == null || title.isBlank()) {
                    continue;
                }
                final var authors = (List<Object>) doc.get("author_name");
                final var author = authors != null && !authors.isEmpty()
                        ? String.join(", ", authors.stream().limit(2).map(String::valueOf).toList())
                        : "Inconnu";
                final var publishers = (List<Object>) doc.get("publisher");
                final var publisher = publishers != null && !publishers.isEmpty()
                        ? String.valueOf(publishers.get(0))
                        : null;
                final var yearObj = doc.get("first_publish_year");
                final int year = yearObj instanceof Number n ? n.intValue() : 0;

                String coverUrl = null;
                final var coverId = doc.get("cover_i");
                if (coverId instanceof Number n && n.longValue() > 0) {
                    coverUrl = "https://covers.openlibrary.org/b/id/" + n.longValue() + "-M.jpg";
                }

                String isbn = null;
                final var isbns = (List<Object>) doc.get("isbn");
                if (isbns != null) {
                    for (final var candidate : isbns) {
                        final var norm = normalizeBarcode(String.valueOf(candidate));
                        if (norm.length() == 13) {
                            isbn = norm;
                            break;
                        }
                        if (isbn == null && norm.length() == 10) {
                            isbn = norm;
                        }
                    }
                }
                if (isbn == null || isbn.isBlank()) {
                    final var key = String.valueOf(doc.getOrDefault("key", UUID.randomUUID().toString()));
                    isbn = "OL" + key.replaceAll("[^0-9A-Za-z]", "");
                    if (isbn.length() > 30) {
                        isbn = isbn.substring(0, 30);
                    }
                }

                final var subjectsRaw = (List<Object>) doc.get("subject");
                final var subjects = subjectsRaw != null
                        ? subjectsRaw.stream().map(String::valueOf).filter(s -> s.length() <= 28).limit(5).toList()
                        : List.<String>of();
                final var detectedType = requestedType != null
                        ? requestedType
                        : detectBookMediaType(subjects, List.of(), title);
                final var tags = formatTags(subjects);

                String summary = null;
                final var firstSentence = doc.get("first_sentence");
                if (firstSentence instanceof List<?> list && !list.isEmpty()) {
                    summary = truncateSummary(String.valueOf(list.get(0)));
                } else if (firstSentence instanceof String s) {
                    summary = truncateSummary(s);
                }

                out.add(new Book(
                        null,
                        isbn,
                        title.trim(),
                        author,
                        publisher,
                        coverUrl,
                        detectedType.name(),
                        year,
                        null,
                        null,
                        "openlibrary",
                        summary,
                        tags));
            }
            return out;
        } catch (final Exception e) {
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    public static List<Book> parseMusicBrainzSearch(
            final String json, final MediaType requestedType, final String coverArtBaseUrl, final JsonMapper jsonMapper) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, json);
            final var releases = (List<Map<String, Object>>) root.get("releases");
            if (releases == null || releases.isEmpty()) {
                return List.of();
            }
            final var out = new ArrayList<Book>();
            for (final var release : releases) {
                final var title = (String) release.get("title");
                if (title == null || title.isBlank()) {
                    continue;
                }
                final var mbid = (String) release.get("id");
                String artist = "Inconnu";
                final var credits = (List<Map<String, Object>>) release.get("artist-credit");
                if (credits != null && !credits.isEmpty()) {
                    final var sb = new StringBuilder();
                    for (final var c : credits) {
                        final var name = (String) c.get("name");
                        if (name != null) {
                            sb.append(name);
                        }
                        final var join = (String) c.get("joinphrase");
                        if (join != null) {
                            sb.append(join);
                        }
                    }
                    if (!sb.isEmpty()) {
                        artist = sb.toString().trim();
                    }
                }
                String label = null;
                final var labelInfos = (List<Map<String, Object>>) release.get("label-info");
                if (labelInfos != null && !labelInfos.isEmpty()) {
                    final var lbl = (Map<String, Object>) labelInfos.get(0).get("label");
                    if (lbl != null) {
                        label = (String) lbl.get("name");
                    }
                }
                final int year = extractYear((String) release.get("date"));

                MediaType detectedType = requestedType;
                if (detectedType == null) {
                    detectedType = MediaType.CD;
                    final var media = (List<Map<String, Object>>) release.get("media");
                    if (media != null && !media.isEmpty()) {
                        final var format = String.valueOf(media.get(0).getOrDefault("format", "")).toLowerCase(Locale.ROOT);
                        if (format.contains("vinyl") || format.contains("12\"") || format.contains("lp")) {
                            detectedType = MediaType.VINYL;
                        }
                    }
                }

                String barcode = normalizeBarcode((String) release.get("barcode"));
                if (barcode.isBlank()) {
                    barcode = "MB" + (mbid != null ? mbid.replaceAll("[^0-9A-Za-z]", "") : UUID.randomUUID().toString().replace("-", ""));
                    if (barcode.length() > 30) {
                        barcode = barcode.substring(0, 30);
                    }
                }

                final var tagsRaw = (List<Map<String, Object>>) release.get("tags");
                final var tagNames = tagsRaw != null
                        ? tagsRaw.stream().map(t -> String.valueOf(t.getOrDefault("name", ""))).filter(s -> !s.isBlank()).toList()
                        : List.<String>of();
                final var tags = formatTags(tagNames);

                String coverUrl = null;
                if (mbid != null && !mbid.isBlank()) {
                    coverUrl = stripTrailingSlash(coverArtBaseUrl) + "/release/" + mbid + "/front-250";
                }

                final var disamb = (String) release.get("disambiguation");
                final var summary = disamb != null && !disamb.isBlank() ? truncateSummary(disamb) : null;

                out.add(new Book(
                        null,
                        barcode,
                        title.trim(),
                        artist,
                        label,
                        coverUrl,
                        detectedType.name(),
                        year,
                        null,
                        null,
                        "musicbrainz",
                        summary,
                        tags));
            }
            return out;
        } catch (final Exception e) {
            return List.of();
        }
    }

    public static List<Book> mergeSearchResults(
            final List<Book> primary, final List<Book> secondary, final Integer yearFilter, final int limit) {
        final var byKey = new java.util.LinkedHashMap<String, Book>();
        for (final var list : List.of(primary, secondary)) {
            if (list == null) {
                continue;
            }
            for (final var b : list) {
                if (b == null || b.title() == null || b.title().isBlank()) {
                    continue;
                }
                final var key = isIsbn(b.isbn())
                        ? "isbn:" + normalizeBarcode(b.isbn())
                        : "ta:" + b.title().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "")
                                + "|" + (b.author() != null ? b.author().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "") : "");
                final var existing = byKey.get(key);
                if (existing == null) {
                    byKey.put(key, b);
                } else {
                    byKey.put(key, new Book(
                            existing.id(),
                            isIsbn(existing.isbn()) ? existing.isbn() : b.isbn(),
                            existing.title(),
                            !"Inconnu".equals(existing.author()) ? existing.author() : b.author(),
                            existing.publisher() != null ? existing.publisher() : b.publisher(),
                            existing.coverUrl() != null ? existing.coverUrl() : b.coverUrl(),
                            existing.type(),
                            existing.publicationYear() > 0 ? existing.publicationYear() : b.publicationYear(),
                            existing.series() != null ? existing.series() : b.series(),
                            existing.volume() != null ? existing.volume() : b.volume(),
                            existing.source(),
                            existing.summary() != null && !existing.summary().isBlank() ? existing.summary() : b.summary(),
                            existing.tags() != null && !existing.tags().isBlank() ? existing.tags() : b.tags()));
                }
            }
        }
        var merged = new ArrayList<>(byKey.values());
        if (yearFilter != null && yearFilter > 0) {
            final var exact = merged.stream().filter(b -> b.publicationYear() == yearFilter).toList();
            if (!exact.isEmpty()) {
                merged = new ArrayList<>(exact);
            }
        }
        return merged.size() > limit ? merged.subList(0, limit) : merged;
    }

    private static String formatTags(final List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        final var cleaned = new java.util.LinkedHashSet<String>();
        for (final var r : raw) {
            if (r == null) {
                continue;
            }
            for (final var part : r.split("[/,;]")) {
                final var t = part.trim();
                if (!t.isBlank() && t.length() <= 26 && !t.equalsIgnoreCase("general")) {
                    cleaned.add(t);
                    if (cleaned.size() >= 4) {
                        break;
                    }
                }
            }
            if (cleaned.size() >= 4) {
                break;
            }
        }
        return cleaned.isEmpty() ? null : String.join(", ", cleaned);
    }

    private static String truncateSummary(final String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        final var clean = raw.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
        if (clean.length() <= 480) {
            return clean;
        }
        return clean.substring(0, 477).trim() + "…";
    }

    static MediaType detectBookMediaType(
            final List<String> subjects, final List<String> types, final String title) {
        final var combined = (String.join(" ", subjects) + " " + String.join(" ", types) + " " + title)
                .toLowerCase(Locale.ROOT);
        if (combined.contains("bande dessin") || combined.contains("bandes dessin")) {
            return MediaType.BD;
        }
        if (combined.contains("comic") || combined.contains("manga") || combined.contains("graphic novel")) {
            return MediaType.COMICS;
        }
        return MediaType.BOOK;
    }

    static int extractYear(final String date) {
        if (date == null || date.isBlank()) {
            return 0;
        }
        final var m = YEAR_PATTERN.matcher(date);
        if (m.matches()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (final NumberFormatException ignored) {
                return 0;
            }
        }
        return 0;
    }

    @SuppressWarnings("unchecked")
    public static List<Book> parseItunesSearch(
            final String json,
            final MediaType requestedType,
            final boolean isMusic,
            final JsonMapper jsonMapper) {
        return parseItunesSearch(json, requestedType, isMusic, null, jsonMapper);
    }

    @SuppressWarnings("unchecked")
    public static List<Book> parseItunesSearch(
            final String json,
            final MediaType requestedType,
            final boolean isMusic,
            final String requiredLang,
            final JsonMapper jsonMapper) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            final var root = (Map<String, Object>) jsonMapper.fromString(Object.class, json);
            final var results = (List<Map<String, Object>>) root.get("results");
            if (results == null || results.isEmpty()) {
                return List.of();
            }
            final var out = new ArrayList<Book>();
            for (final var item : results) {
                final var title = isMusic
                        ? (String) item.getOrDefault("collectionName", item.get("trackName"))
                        : (String) item.getOrDefault("trackName", item.get("collectionName"));
                if (title == null || title.isBlank()) {
                    continue;
                }
                final var author = item.get("artistName") instanceof String a && !a.isBlank() ? a.trim() : "Inconnu";
                final var releaseDate = item.get("releaseDate") instanceof String d ? d : null;
                final int year = extractYear(releaseDate);
                String coverUrl = item.get("artworkUrl100") instanceof String c && !c.isBlank() ? c.trim() : null;
                if (coverUrl != null) {
                    coverUrl = coverUrl.replace("100x100bb", "600x600bb");
                }
                final var summary = truncateSummary(item.get("description") instanceof String s ? s : null);
                if (!isMusic && requiredLang != null && !requiredLang.isBlank()
                        && !matchesLanguage((title + " " + (summary != null ? summary : "")), requiredLang)) {
                    continue;
                }
                final var rawGenres = new ArrayList<String>();
                if (item.get("genres") instanceof List<?> gList) {
                    for (final var g : gList) {
                        if (g != null) rawGenres.add(String.valueOf(g));
                    }
                } else if (item.get("primaryGenreName") instanceof String pg && !pg.isBlank()) {
                    rawGenres.add(pg);
                }
                final var tags = formatTags(rawGenres);
                final var idObj = isMusic ? item.get("collectionId") : item.get("trackId");
                final var idStr = idObj != null ? "ITUNES-" + idObj : "ITUNES-" + Math.abs((title + author).hashCode());

                final MediaType type;
                if (requestedType != null) {
                    type = requestedType;
                } else if (isMusic) {
                    type = MediaType.CD;
                } else {
                    type = detectBookMediaType(rawGenres, List.of(), title);
                }

                out.add(new Book(
                        UUID.randomUUID().toString(),
                        idStr,
                        title.trim(),
                        author,
                        null,
                        coverUrl,
                        type.name(),
                        year,
                        null,
                        null,
                        "itunes",
                        summary,
                        tags));
            }
            return out;
        } catch (final Exception e) {
            return List.of();
        }
    }

    public static List<Book> parseBnfSruSearch(
            final String xml, final MediaType requestedType, final String bnfBaseUrl) {
        if (xml == null || xml.isBlank()) {
            return List.of();
        }
        try {
            final var factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            final Document doc = factory.newDocumentBuilder()
                    .parse(new InputSource(new StringReader(xml)));

            final NodeList records = doc.getElementsByTagNameNS("*", "record");
            if (records.getLength() == 0) {
                return List.of();
            }
            final var out = new ArrayList<Book>();
            for (int i = 0; i < records.getLength(); i++) {
                if (!(records.item(i) instanceof org.w3c.dom.Element recordEl)) {
                    continue;
                }
                final var titles = textValues(recordEl, "title");
                if (titles.isEmpty()) {
                    continue;
                }
                final var rawTitle = titles.get(0);
                final var title = rawTitle.contains(" / ") ? rawTitle.substring(0, rawTitle.indexOf(" / ")).trim() : rawTitle;
                if (title.isBlank()) {
                    continue;
                }
                final var creators = textValues(recordEl, "creator");
                final var author = creators.isEmpty() ? "Inconnu" : String.join(", ", creators);
                final var publishers = textValues(recordEl, "publisher");
                final var publisher = publishers.isEmpty() ? null : publishers.get(0);
                final var dates = textValues(recordEl, "date");
                final int year = dates.isEmpty() ? 0 : extractYear(dates.get(0));
                final var subjects = textValues(recordEl, "subject");
                final var types = textValues(recordEl, "type");
                final var descriptions = textValues(recordEl, "description");
                final var summary = descriptions.isEmpty() ? null : truncateSummary(descriptions.get(0));
                final var tags = formatTags(subjects);

                String ark = null;
                String isbn = null;
                for (final var id : textValues(recordEl, "identifier")) {
                    final var m = ARK_PATTERN.matcher(id);
                    if (ark == null && m.find()) {
                        ark = m.group(1);
                    }
                    final var cleaned = normalizeBarcode(id.replaceFirst("(?i)^ISBN\\s*:?\\s*", ""));
                    if (isbn == null && isIsbn(cleaned)) {
                        isbn = cleaned;
                    }
                }
                if (isbn == null) {
                    isbn = ark != null ? "BNF-" + ark.replaceAll("[^A-Za-z0-9]", "") : "BNF-" + Math.abs((title + author).hashCode());
                }
                final var coverUrl = ark != null
                        ? stripTrailingSlash(bnfBaseUrl) + "/couverture?appName=NE&appVersion=1&ark=" + ark
                        : null;
                final var type = requestedType != null
                        ? requestedType
                        : detectBookMediaType(subjects, types, title);

                out.add(new Book(
                        UUID.randomUUID().toString(),
                        isbn,
                        title,
                        author,
                        publisher,
                        coverUrl,
                        type.name(),
                        year,
                        null,
                        null,
                        "bnf",
                        summary,
                        tags));
            }
            return out;
        } catch (final Exception e) {
            return List.of();
        }
    }

    static boolean matchesLanguage(final String text, final String iso2) {
        if (text == null || text.isBlank() || iso2 == null || iso2.isBlank()) {
            return true;
        }
        final var lower = " " + text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}]+", " ") + " ";
        final int frScore = countHits(lower, " le ", " la ", " les ", " des ", " une ", " dans ", " avec ", " pour ", " qui ", " est ", " sans ", " sur ", " par ", " aux ");
        final int enScore = countHits(lower, " the ", " and ", " with ", " without ", " from ", " that ", " this ", " his ", " her ", " into ", " when ", " what ");
        final int deScore = countHits(lower, " der ", " die ", " das ", " und ", " ein ", " eine ", " mit ", " von ", " dem ", " den ", " sich ", " auf ", " ist ", " bd ");
        final int esScore = countHits(lower, " el ", " los ", " las ", " una ", " con ", " por ", " para ", " del ", " que ", " como ");
        return switch (iso2) {
            case "fr" -> frScore > 0 && frScore >= enScore && frScore >= deScore;
            case "en" -> enScore > 0 && enScore >= frScore && enScore >= deScore;
            case "de" -> deScore > 0 && deScore >= frScore && deScore >= enScore;
            case "es" -> esScore > 0 && esScore >= enScore && esScore >= deScore;
            default -> true;
        };
    }

    private static int countHits(final String paddedLower, final String... markers) {
        int count = 0;
        for (final var m : markers) {
            if (paddedLower.contains(m)) {
                count++;
            }
        }
        return count;
    }

    private static List<String> textValues(final org.w3c.dom.Element el, final String localName) {
        final NodeList nodes = el.getElementsByTagNameNS("*", localName);
        final var result = new ArrayList<String>();
        for (int i = 0; i < nodes.getLength(); i++) {
            final var text = nodes.item(i).getTextContent();
            if (text != null && !text.isBlank()) {
                result.add(text.trim());
            }
        }
        return result;
    }

    private static List<String> textValues(final Document doc, final String localName) {
        final NodeList nodes = doc.getElementsByTagNameNS("*", localName);
        final var result = new ArrayList<String>();
        for (int i = 0; i < nodes.getLength(); i++) {
            final var text = nodes.item(i).getTextContent();
            if (text != null && !text.isBlank()) {
                result.add(text.trim());
            }
        }
        return result;
    }

    private static String stripTrailingSlash(final String url) {
        if (url == null) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
