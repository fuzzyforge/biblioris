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

import io.fuzzyforge.katalog.persistence.UserBookEntity;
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

    public List<UserBookEntity> findAllByUserId(final String userId) {
        return txMgr.read(connection ->
                database.query(connection, UserBookEntity.class,
                        "SELECT * FROM user_books WHERE user_id = ?",
                        b -> b.bind(userId)));
    }

    public Optional<UserBookEntity> findById(final String id) {
        return txMgr.read(connection ->
                database.query(connection, UserBookEntity.class,
                                "SELECT * FROM user_books WHERE id = ?",
                                b -> b.bind(id))
                        .stream().findFirst());
    }

    public Optional<UserBookEntity> findByUserIdAndBookId(final String userId, final String bookId) {
        return txMgr.read(connection ->
                database.query(connection, UserBookEntity.class,
                                "SELECT * FROM user_books WHERE user_id = ? AND book_id = ?",
                                b -> b.bind(userId).bind(bookId))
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

    public void delete(final String userId, final String id) {
        txMgr.write(connection -> {
            database.execute(connection,
                    "DELETE FROM user_books WHERE user_id = ? AND id = ?",
                    b -> b.bind(userId).bind(id));
            return null;
        });
    }
}
