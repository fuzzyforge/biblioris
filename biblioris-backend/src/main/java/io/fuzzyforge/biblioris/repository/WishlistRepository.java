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

    public List<WishlistEntity> findAllByUserId(final String userId) {
        return txMgr.read(connection ->
                database.query(connection, WishlistEntity.class,
                        "SELECT * FROM wishlist WHERE user_id = ?",
                        b -> b.bind(userId)));
    }

    public Optional<WishlistEntity> findByUserIdAndBookId(final String userId, final String bookId) {
        return txMgr.read(connection ->
                database.query(connection, WishlistEntity.class,
                                "SELECT * FROM wishlist WHERE user_id = ? AND book_id = ?",
                                b -> b.bind(userId).bind(bookId))
                        .stream().findFirst());
    }

    public WishlistEntity save(final WishlistEntity item) {
        return txMgr.write(connection ->
                database.insert(connection, item));
    }

    public void delete(final String userId, final String id) {
        txMgr.write(connection -> {
            database.execute(connection, queries.deleteByUserAndId(), b -> b.bind(userId).bind(id));
            return null;
        });
    }

    private record Queries(String deleteByUserAndId) {
        private Queries(final ContextLessDatabase database) {
            this("DELETE FROM " + database.entity(WishlistEntity.class).getTable() + " WHERE user_id = ? AND id = ?");
        }
    }
}
