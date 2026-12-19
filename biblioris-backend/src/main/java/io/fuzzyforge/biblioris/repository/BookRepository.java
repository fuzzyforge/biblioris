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

package io.fuzzyforge.biblioris.repository;

import io.fuzzyforge.biblioris.persistence.BookEntity;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.persistence.api.ContextLessDatabase;
import io.yupiik.fusion.persistence.api.TransactionManager;

import java.util.List;
import java.util.Optional;

import static java.util.Optional.ofNullable;

@ApplicationScoped
public class BookRepository {

    private final ContextLessDatabase database;
    private final TransactionManager txMgr;

    public BookRepository(final ContextLessDatabase database,
                          final TransactionManager txMgr) {
        this.database = database;
        this.txMgr = txMgr;
    }

    public List<BookEntity> findAll() {
        return txMgr.read(connection ->
                database.findAll(connection, BookEntity.class));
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
}