package io.fuzzyforge.biblioris.endpoint;

import io.fuzzyforge.biblioris.model.Book;
import io.fuzzyforge.biblioris.service.BookLookupService;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.util.List;
import java.util.logging.Logger;

@ApplicationScoped
public class BookEndpoint {

    private static final Logger log = Logger.getLogger(BookEndpoint.class.getName());
    private static final String LOOKUP_PREFIX = "/api/books/lookup/";

    private final JsonMapper jsonMapper;
    private final BookLookupService bookLookupService;

    public BookEndpoint(final JsonMapper jsonMapper,
                        final BookLookupService bookLookupService) {
        this.jsonMapper = jsonMapper;
        this.bookLookupService = bookLookupService;
    }

    @HttpMatcher(methods = "GET", path = "/api/books", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response findAll(final Request request) {
        final var path = request.path();
        log.info("path reçu : " + path);
        final var isbn = path.substring(LOOKUP_PREFIX.length());
        log.info("ISBN extrait : " + isbn);
        final var books = List.of(
                new Book("1", "9782205057003", "Astérix le Gaulois",
                        "Goscinny & Uderzo", "Dargaud", null, "COMIC", 1961)
        );
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(books))
                .build();
    }

    @HttpMatcher(methods = "GET", path = "/api/books/lookup/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response lookupByIsbn(final Request request) {
        final var path = request.path();
        log.info("path reçu : " + path);
        final var isbn = path.substring(LOOKUP_PREFIX.length());
        log.info("ISBN extrait : " + isbn);
        return bookLookupService.lookupByIsbn(isbn)
                .map(book -> Response.of()
                        .status(200)
                        .header("Content-Type", "application/json")
                        .body(jsonMapper.toString(book))
                        .build())
                .orElse(Response.of()
                        .status(404)
                        .header("Content-Type", "application/json")
                        .body("{\"error\":\"Livre non trouvé pour l'ISBN: " + isbn + "\"}")
                        .build());
    }
}