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
import java.util.logging.Level;
import java.util.logging.Logger;

@ApplicationScoped
public class UserBookRepository {

    private static final Logger log = Logger.getLogger(UserBookRepository.class.getName());

    private final ContextLessDatabase database;
    private final TransactionManager txMgr;

    public UserBookRepository(final ContextLessDatabase database,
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
                database.execute(connection, "ALTER TABLE user_books ADD COLUMN IF NOT EXISTS location VARCHAR(255)", b -> {});
                database.execute(connection, "ALTER TABLE user_books ADD COLUMN IF NOT EXISTS loaned_to VARCHAR(128)", b -> {});
                database.execute(connection, "ALTER TABLE user_books ADD COLUMN IF NOT EXISTS loaned_at TIMESTAMP", b -> {});
                database.execute(connection, "CREATE INDEX IF NOT EXISTS idx_user_books_book_id ON user_books(book_id)", b -> {});
                return null;
            });
        } catch (final RuntimeException e) {
            log.log(Level.WARNING, "Unable to auto-migrate user_books columns (location, loaned_to, loaned_at)", e);
        }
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

    public int countOtherOwners(final String bookId, final String excludeUserId) {
        return txMgr.read(connection ->
                (int) database.query(connection, UserBookEntity.class,
                                "SELECT * FROM user_books WHERE book_id = ?",
                                b -> b.bind(bookId))
                        .stream()
                        .filter(e -> !excludeUserId.equals(e.userId()))
                        .count());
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
