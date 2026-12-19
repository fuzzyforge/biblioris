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

import io.fuzzyforge.katalog.persistence.CollectionEntity;
import io.fuzzyforge.katalog.persistence.CollectionItemEntity;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.persistence.api.ContextLessDatabase;
import io.yupiik.fusion.persistence.api.TransactionManager;

import java.util.List;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

@ApplicationScoped
public class CollectionRepository {

    private static final Logger log = Logger.getLogger(CollectionRepository.class.getName());

    private final ContextLessDatabase database;
    private final TransactionManager txMgr;

    public CollectionRepository(final ContextLessDatabase database,
                                final TransactionManager txMgr) {
        this.database = database;
        this.txMgr = txMgr;
        ensureTables();
    }

    private void ensureTables() {
        if (database == null || txMgr == null) {
            return;
        }
        try {
            txMgr.write(connection -> {
                database.execute(connection, """
                        CREATE TABLE IF NOT EXISTS collections (
                            id           VARCHAR(36)  PRIMARY KEY,
                            user_id      VARCHAR(128) NOT NULL DEFAULT 'local',
                            name         VARCHAR(128) NOT NULL,
                            description  TEXT,
                            accent_color VARCHAR(32),
                            created_at   TIMESTAMP    NOT NULL DEFAULT NOW()
                        )
                        """, b -> {});
                database.execute(connection, """
                        CREATE TABLE IF NOT EXISTS collection_items (
                            id            VARCHAR(36)  PRIMARY KEY,
                            collection_id VARCHAR(36)  NOT NULL REFERENCES collections(id) ON DELETE CASCADE,
                            book_id       VARCHAR(36)  NOT NULL REFERENCES books(id),
                            added_at      TIMESTAMP    NOT NULL DEFAULT NOW(),
                            UNIQUE (collection_id, book_id)
                        )
                        """, b -> {});
                return null;
            });
        } catch (final RuntimeException e) {
            log.log(Level.WARNING, "Unable to auto-create collections tables", e);
        }
    }

    public List<CollectionEntity> findAllByUserId(final String userId) {
        return txMgr.read(connection ->
                database.query(connection, CollectionEntity.class,
                        "SELECT * FROM collections WHERE user_id = ? ORDER BY created_at DESC",
                        b -> b.bind(userId)));
    }

    public Optional<CollectionEntity> findById(final String id) {
        return txMgr.read(connection ->
                database.query(connection, CollectionEntity.class,
                                "SELECT * FROM collections WHERE id = ?",
                                b -> b.bind(id))
                        .stream().findFirst());
    }

    public CollectionEntity save(final CollectionEntity entity) {
        return txMgr.write(connection -> database.insert(connection, entity));
    }

    public void delete(final String userId, final String id) {
        txMgr.write(connection -> {
            database.execute(connection,
                    "DELETE FROM collections WHERE user_id = ? AND id = ?",
                    b -> b.bind(userId).bind(id));
            return null;
        });
    }

    public List<CollectionItemEntity> findAllItemsByUserId(final String userId) {
        return txMgr.read(connection ->
                database.query(connection, CollectionItemEntity.class,
                        "SELECT ci.* FROM collection_items ci " +
                                "JOIN collections c ON c.id = ci.collection_id " +
                                "WHERE c.user_id = ?",
                        b -> b.bind(userId)));
    }

    public List<String> findBookIds(final String collectionId) {
        return txMgr.read(connection ->
                database.query(connection, CollectionItemEntity.class,
                                "SELECT * FROM collection_items WHERE collection_id = ?",
                                b -> b.bind(collectionId))
                        .stream()
                        .map(CollectionItemEntity::bookId)
                        .toList());
    }

    public void addItem(final String collectionId, final String bookId) {
        txMgr.write(connection -> {
            final var existing = database.query(connection, CollectionItemEntity.class,
                    "SELECT * FROM collection_items WHERE collection_id = ? AND book_id = ?",
                    b -> b.bind(collectionId).bind(bookId));
            if (existing.isEmpty()) {
                database.insert(connection, new CollectionItemEntity(null, collectionId, bookId, null));
            }
            return null;
        });
    }

    public void removeItem(final String collectionId, final String bookId) {
        txMgr.write(connection -> {
            database.execute(connection,
                    "DELETE FROM collection_items WHERE collection_id = ? AND book_id = ?",
                    b -> b.bind(collectionId).bind(bookId));
            return null;
        });
    }
}
