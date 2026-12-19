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

package io.fuzzyforge.katalog.repository;

import io.fuzzyforge.katalog.persistence.BookEntity;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.persistence.api.ContextLessDatabase;
import io.yupiik.fusion.persistence.api.TransactionManager;

import java.util.List;
import java.util.Optional;
import java.util.logging.Logger;

@ApplicationScoped
public class BookRepository {

    private static final Logger log = Logger.getLogger(BookRepository.class.getName());

    private final ContextLessDatabase database;
    private final TransactionManager txMgr;

    public BookRepository(final ContextLessDatabase database,
                          final TransactionManager txMgr) {
        this.database = database;
        this.txMgr = txMgr;
        ensureSchemaColumns();
    }

    private void ensureSchemaColumns() {
        if (database == null || txMgr == null) {
            return;
        }
        try {
            txMgr.write(connection -> {
                database.execute(connection, "ALTER TABLE books ADD COLUMN IF NOT EXISTS summary TEXT", b -> {});
                database.execute(connection, "ALTER TABLE books ADD COLUMN IF NOT EXISTS tags TEXT", b -> {});
                return null;
            });
        } catch (final Exception e) {
            log.warning("Schema auto-migration skipped: " + e.getMessage());
        }
    }

    public List<BookEntity> findAll() {
        return txMgr.read(connection ->
                database.findAll(connection, BookEntity.class));
    }

    public List<BookEntity> findAllInUserWishlist(final String userId) {
        return txMgr.read(connection ->
                database.query(connection, BookEntity.class,
                        "SELECT b.* FROM books b JOIN wishlist w ON w.book_id = b.id WHERE w.user_id = ?",
                        b -> b.bind(userId)));
    }

    // BookRepository
    public Optional<BookEntity> findById(final String id) {
        return txMgr.read(connection ->
                database.query(connection, BookEntity.class,
                                "SELECT * FROM books WHERE id = ?",
                                b -> b.bind(id))
                        .stream().findFirst());
    }

    public Optional<BookEntity> findByIsbn(final String isbn) {
        return txMgr.read(connection ->
                database.query(connection, BookEntity.class,
                                "SELECT * FROM books WHERE isbn = ?",
                                b -> b.bind(isbn))
                        .stream().findFirst());
    }

    public BookEntity save(final BookEntity book) {
        return txMgr.write(connection ->
                database.insert(connection, book));
    }

    public BookEntity update(final BookEntity book) {
        return txMgr.write(connection ->
                database.update(connection, book));
    }
}