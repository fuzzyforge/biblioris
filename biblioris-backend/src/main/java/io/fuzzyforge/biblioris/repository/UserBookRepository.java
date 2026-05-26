package io.fuzzyforge.biblioris.repository;

import io.fuzzyforge.biblioris.persistence.UserBookEntity;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.persistence.api.ContextLessDatabase;
import io.yupiik.fusion.persistence.api.TransactionManager;

import java.util.List;
import java.util.Optional;

@ApplicationScoped
public class UserBookRepository {

    private final ContextLessDatabase database;
    private final TransactionManager txMgr;

    public UserBookRepository(final ContextLessDatabase database,
                              final TransactionManager txMgr) {
        this.database = database;
        this.txMgr = txMgr;
    }

    public List<UserBookEntity> findAll() {
        return txMgr.read(connection ->
                database.findAll(connection, UserBookEntity.class));
    }

    public Optional<UserBookEntity> findById(final String id) {
        return txMgr.read(connection ->
                database.query(connection, UserBookEntity.class,
                                "SELECT * FROM user_books WHERE id = ?",
                                b -> b.bind(id))
                        .stream().findFirst());
    }

    public Optional<UserBookEntity> findByBookId(final String bookId) {
        return txMgr.read(connection ->
                database.query(connection, UserBookEntity.class,
                                "SELECT * FROM user_books WHERE book_id = ?",
                                b -> b.bind(bookId))
                        .stream().findFirst());
    }

    public UserBookEntity save(final UserBookEntity userBook) {
        return txMgr.write(connection ->
                database.insert(connection, userBook));
    }

    public UserBookEntity update(final UserBookEntity userBook) {
        return txMgr.write(connection ->
                database.update(connection, userBook));
    }
}