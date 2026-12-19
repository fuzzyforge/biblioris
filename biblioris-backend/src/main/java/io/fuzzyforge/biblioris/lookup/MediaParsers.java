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

package io.fuzzyforge.biblioris.lookup;

import io.fuzzyforge.biblioris.model.Book;
import io.fuzzyforge.biblioris.model.MediaType;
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
