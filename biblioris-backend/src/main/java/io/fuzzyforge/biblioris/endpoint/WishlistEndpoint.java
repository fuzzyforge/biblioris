package io.fuzzyforge.biblioris.endpoint;

import io.fuzzyforge.biblioris.model.WishlistItem;
import io.fuzzyforge.biblioris.persistence.WishlistEntity;
import io.fuzzyforge.biblioris.repository.BookRepository;
import io.fuzzyforge.biblioris.repository.WishlistRepository;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.util.logging.Logger;

@ApplicationScoped
public class WishlistEndpoint {

    private static final Logger log = Logger.getLogger(WishlistEndpoint.class.getName());
    private static final String BASE = "/api/wishlist/";

    private final JsonMapper jsonMapper;
    private final WishlistRepository wishlistRepository;
    private final BookRepository bookRepository;

    public WishlistEndpoint(final JsonMapper jsonMapper,
                            final WishlistRepository wishlistRepository,
                            final BookRepository bookRepository) {
        this.jsonMapper = jsonMapper;
        this.wishlistRepository = wishlistRepository;
        this.bookRepository = bookRepository;
    }

    @HttpMatcher(methods = "GET", path = "/api/wishlist", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response findAll(final Request request) {
        final var items = wishlistRepository.findAll()
                .stream()
                .map(e -> new WishlistItem(e.id(), e.bookId(), e.addedAt()))
                .toList();
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(items))
                .build();
    }

    @HttpMatcher(methods = "POST", path = "/api/wishlist/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response add(final Request request) {
        final var bookId = request.path().substring(BASE.length());
        log.info("Ajout wishlist pour bookId : " + bookId);

        // Vérifie que le livre existe
        final var book = bookRepository.findById(bookId);
        if (book.isEmpty()) {
            return Response.of()
                    .status(404)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Livre non trouvé\"}")
                    .build();
        }

        final var existing = wishlistRepository.findByBookId(bookId);
        if (existing.isPresent()) {
            return Response.of()
                    .status(409)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Livre déjà dans la wishlist\"}")
                    .build();
        }
        final var entity = new WishlistEntity(null, bookId, null);
        final var saved = wishlistRepository.save(entity);
        return Response.of()
                .status(201)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(new WishlistItem(
                        saved.id(), saved.bookId(), saved.addedAt())))
                .build();
    }

    @HttpMatcher(methods = "DELETE", path = "/api/wishlist/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response remove(final Request request) {
        final var id = request.path().substring(BASE.length());
        log.info("Suppression wishlist id : " + id);
        wishlistRepository.delete(id);
        return Response.of()
                .status(204)
                .build();
    }
}