package io.fuzzyforge.biblioris.repository;

import io.fuzzyforge.biblioris.persistence.WishlistEntity;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.persistence.api.ContextLessDatabase;
import io.yupiik.fusion.persistence.api.TransactionManager;

import java.util.List;
import java.util.Optional;

import static java.util.Optional.ofNullable;

@ApplicationScoped
public class WishlistRepository {

    private final ContextLessDatabase database;
    private final TransactionManager txMgr;
    private final Queries queries;

    public WishlistRepository(final ContextLessDatabase database,
                              final TransactionManager txMgr) {
        this.database = database;
        this.txMgr = txMgr;
        this.queries = ofNullable(database).map(Queries::new).orElse(null);
    }

    public List<WishlistEntity> findAll() {
        return txMgr.read(connection ->
                database.findAll(connection, WishlistEntity.class));
    }

    public Optional<WishlistEntity> findByBookId(final String bookId) {
        return txMgr.read(connection ->
                database.query(connection, WishlistEntity.class,
                                "SELECT * FROM wishlist WHERE book_id = ?",
                                b -> b.bind(bookId))
                        .stream().findFirst());
    }

    public WishlistEntity save(final WishlistEntity item) {
        return txMgr.write(connection ->
                database.insert(connection, item));
    }

    public void delete(final String id) {
        txMgr.write(connection -> {
            database.execute(connection, queries.deleteById(), b -> b.bind(id));
            return null;
        });
    }

    private record Queries(String deleteById) {
        private Queries(final ContextLessDatabase database) {
            this("DELETE FROM " + database.entity(WishlistEntity.class).getTable() + " WHERE id = ?");
        }
    }
}