package io.fuzzyforge.biblioris.endpoint;

import io.fuzzyforge.biblioris.model.UserBook;
import io.fuzzyforge.biblioris.persistence.UserBookEntity;
import io.fuzzyforge.biblioris.repository.UserBookRepository;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.framework.build.api.http.HttpMatcher;
import io.yupiik.fusion.http.server.api.Request;
import io.yupiik.fusion.http.server.api.Response;
import io.yupiik.fusion.json.JsonMapper;

import java.util.logging.Logger;

@ApplicationScoped
public class UserBookEndpoint {

    private static final Logger log = Logger.getLogger(UserBookEndpoint.class.getName());
    private static final String BASE = "/api/user-books/";

    private final JsonMapper jsonMapper;
    private final UserBookRepository userBookRepository;

    public UserBookEndpoint(final JsonMapper jsonMapper,
                            final UserBookRepository userBookRepository) {
        this.jsonMapper = jsonMapper;
        this.userBookRepository = userBookRepository;
    }

    @HttpMatcher(methods = "GET", path = "/api/user-books", pathMatching = HttpMatcher.PathMatching.EXACT)
    public Response findAll(final Request request) {
        final var userBooks = userBookRepository.findAll()
                .stream()
                .map(e -> new UserBook(e.id(), e.bookId(), e.status(),
                        e.rating(), e.review(), e.addedAt()))
                .toList();
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(userBooks))
                .build();
    }

    @HttpMatcher(methods = "POST", path = "/api/user-books/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response create(final Request request) {
        final var bookId = request.path().substring(BASE.length());
        log.info("Ajout user-book pour bookId : " + bookId);
        final var existing = userBookRepository.findByBookId(bookId);
        if (existing.isPresent()) {
            return Response.of()
                    .status(409)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"Livre déjà dans votre bibliothèque\"}")
                    .build();
        }
        final var entity = new UserBookEntity(null, bookId, "TO_READ", null, null, null);
        final var saved = userBookRepository.save(entity);
        return Response.of()
                .status(201)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(new UserBook(saved.id(), saved.bookId(),
                        saved.status(), saved.rating(), saved.review(), saved.addedAt())))
                .build();
    }

    @HttpMatcher(methods = "PUT", path = "/api/user-books/", pathMatching = HttpMatcher.PathMatching.STARTS_WITH)
    public Response update(final Request request, final UserBook userBook) {
        final var id = request.path().substring(BASE.length());
        log.info("Mise à jour user-book id : " + id);
        final var existing = userBookRepository.findById(id);
        if (existing.isEmpty()) {
            return Response.of()
                    .status(404)
                    .header("Content-Type", "application/json")
                    .body("{\"error\":\"UserBook non trouvé\"}")
                    .build();
        }
        final var entity = new UserBookEntity(
                id,
                existing.get().bookId(),
                userBook.status(),
                userBook.rating(),
                userBook.review(),
                existing.get().addedAt());
        final var updated = userBookRepository.update(entity);
        return Response.of()
                .status(200)
                .header("Content-Type", "application/json")
                .body(jsonMapper.toString(new UserBook(
                        updated.id(), updated.bookId(), updated.status(),
                        updated.rating(), updated.review(), updated.addedAt())))
                .build();
    }
}