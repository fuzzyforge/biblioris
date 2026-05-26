package io.fuzzyforge.biblioris.service;

import io.fuzzyforge.biblioris.model.Book;
import io.fuzzyforge.biblioris.model.GoogleBooksResponse;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;

@ApplicationScoped
public class BookLookupService {

    private static final Logger log = Logger.getLogger(BookLookupService.class.getName());
    private static final String GOOGLE_BOOKS_URL =
            "https://www.googleapis.com/books/v1/volumes?q=isbn:";
    private static final String OPEN_LIBRARY_URL =
            "https://openlibrary.org/api/books?bibkeys=ISBN:";
    private static final String OPEN_LIBRARY_PARAMS =
            "&format=json&jscmd=data";

    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;

    public BookLookupService(final JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
        this.httpClient = HttpClient.newHttpClient();
    }

    public Optional<Book> lookupByIsbn(final String isbn) {
        log.info("Looking up ISBN: " + isbn);
        final var google = lookupFromGoogleBooks(isbn);
        if (google.isPresent()) return google;
        log.info("Google Books failed, trying Open Library for ISBN: " + isbn);
        return lookupFromOpenLibrary(isbn);
    }

    private Optional<Book> lookupFromGoogleBooks(final String isbn) {
        try {
            final var request = HttpRequest.newBuilder()
                    .uri(URI.create(GOOGLE_BOOKS_URL + isbn))
                    .header("User-Agent", "Biblioris/0.1 (FuzzyForge; contact@fuzzyforge.io)")
                    .GET()
                    .build();
            final var response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warning("Google Books returned " + response.statusCode());
                return Optional.empty();
            }
            final var gbResponse = jsonMapper.fromString(
                    GoogleBooksResponse.class, response.body());
            if (gbResponse.totalItems() == 0
                    || gbResponse.items() == null
                    || gbResponse.items().isEmpty()) {
                return Optional.empty();
            }
            final var item = gbResponse.items().get(0);
            final var info = item.volumeInfo();
            final var author = info.authors() != null
                    ? String.join(", ", info.authors()) : "Inconnu";
            final var coverUrl = info.imageLinks() != null
                    ? info.imageLinks().thumbnail() : null;
            final var year = info.publishedDate() != null
                    && info.publishedDate().length() >= 4
                    ? Integer.parseInt(info.publishedDate().substring(0, 4)) : 0;
            return Optional.of(new Book(
                    UUID.randomUUID().toString(), isbn,
                    info.title(), author, info.publisher(),
                    coverUrl, "BOOK", year));
        } catch (final Exception e) {
            log.severe("Google Books error: " + e.getMessage());
            return Optional.empty();
        }
    }

    private Optional<Book> lookupFromOpenLibrary(final String isbn) {
        try {
            final var url = OPEN_LIBRARY_URL + isbn + OPEN_LIBRARY_PARAMS;
            final var request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("User-Agent", "Biblioris/0.1 (FuzzyForge; contact@fuzzyforge.io)")
                    .GET()
                    .build();
            final var response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                log.warning("Open Library returned " + response.statusCode());
                return Optional.empty();
            }

            // Fusion désérialise Object → Map<String, Object>
            @SuppressWarnings("unchecked")
            final var root = (java.util.Map<String, Object>)
                    jsonMapper.fromString(Object.class, response.body());

            final var key = "ISBN:" + isbn;

            @SuppressWarnings("unchecked")
            final var bookData = (java.util.Map<String, Object>) root.get(key);
            if (bookData == null) {
                log.warning("No data for key: " + key);
                return Optional.empty();
            }

            final var title = (String) bookData.get("title");
            final var publishDate = (String) bookData.getOrDefault("publish_date", "0");

            @SuppressWarnings("unchecked")
            final var authors = (java.util.List<java.util.Map<String, Object>>)
                    bookData.get("authors");
            final var author = authors != null && !authors.isEmpty()
                    ? (String) authors.get(0).get("name") : "Inconnu";

            @SuppressWarnings("unchecked")
            final var publishers = (java.util.List<java.util.Map<String, Object>>)
                    bookData.get("publishers");
            final var publisher = publishers != null && !publishers.isEmpty()
                    ? (String) publishers.get(0).get("name") : null;

            @SuppressWarnings("unchecked")
            final var cover = (java.util.Map<String, Object>) bookData.get("cover");
            final var coverUrl = cover != null ? (String) cover.get("medium") : null;

            return Optional.of(new Book(
                    UUID.randomUUID().toString(), isbn,
                    title, author, publisher, coverUrl, "BOOK", extractYear(publishDate)));

        } catch (final Exception e) {
            log.severe("Open Library error: " + e.getMessage());
            return Optional.empty();
        }
    }

    private int extractYear(final String date) {
        // formats possibles : "2003", "January 2003", "2003-01-01"
        try {
            return Integer.parseInt(date.replaceAll(".*?(\\d{4}).*", "$1"));
        } catch (final Exception e) {
            return 0;
        }
    }
}