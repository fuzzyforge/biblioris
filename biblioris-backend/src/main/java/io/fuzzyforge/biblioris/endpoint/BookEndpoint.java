package io.fuzzyforge.biblioris.endpoint;

import io.fuzzyforge.biblioris.persistence.BookEntity;
import io.fuzzyforge.biblioris.repository.BookRepository;
import io.fuzzyforge.biblioris.service.BookLookupService;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.util.logging.Logger;

@ApplicationScoped
public class BookEndpoint {

    private static final Logger log = Logger.getLogger(BookEndpoint.class.getName());
    private static final String LOOKUP_PREFIX = "/api/books/lookup/";
    private static final String ADD_PREFIX = "/api/books/add/";

    private final JsonMapper jsonMapper;
    private final BookLookupService bookLookupService;
    private final BookRepository bookRepository;

    public BookEndpoint(final JsonMapper jsonMapper,
                        final BookLookupService bookLookupService,
                        final BookRepository bookRepository) {
        this.jsonMapper = jsonMapper;
        this.bookLookupService = bookLookupService;
        this.bookRepository = bookRepository;
    }

    @HttpMatcher(methods = "GET", path = "/api/books", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response findAll(final Request request) {
        final var books = bookRepository.findAll()
                .stream()
                .map(BookEntity::toBook)
                .toList();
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

    @HttpMatcher(methods = "POST", path = "/api/books/add/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response addByIsbn(final Request request) {
        final var isbn = request.path().substring(ADD_PREFIX.length());
        log.info("Ajout ISBN : " + isbn);
        return bookLookupService.lookupByIsbn(isbn)
                .map(book -> {
                    final var existing = bookRepository.findByIsbn(isbn);
                    if (existing.isPresent()) {
                        return Response.of()
                                .status(409)
                                .header("Content-Type", "application/json")
                                .body("{\"error\":\"Livre déjà dans la bibliothèque\"}")
                                .build();
                    }
                    final var entity = BookEntity.from(book);
                    bookRepository.save(entity);
                    return Response.of()
                            .status(201)
                            .header("Content-Type", "application/json")
                            .body(jsonMapper.toString(entity.toBook()))
                            .build();
                })
                .orElse(Response.of()
                        .status(404)
                        .header("Content-Type", "application/json")
                        .body("{\"error\":\"Livre non trouvé pour l'ISBN: " + isbn + "\"}")
                        .build());
    }
}