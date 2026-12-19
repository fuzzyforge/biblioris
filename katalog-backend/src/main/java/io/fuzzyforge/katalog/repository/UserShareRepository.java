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

import io.fuzzyforge.katalog.persistence.UserShareEntity;
import io.yupiik.fusion.framework.api.scope.ApplicationScoped;
import io.yupiik.fusion.persistence.api.ContextLessDatabase;
import io.yupiik.fusion.persistence.api.TransactionManager;

import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

@ApplicationScoped
public class UserShareRepository {

    private static final Logger log = Logger.getLogger(UserShareRepository.class.getName());

    private final ContextLessDatabase database;
    private final TransactionManager txMgr;

    public UserShareRepository(final ContextLessDatabase database,
                               final TransactionManager txMgr) {
        this.database = database;
        this.txMgr = txMgr;
        ensureTable();
    }

    private void ensureTable() {
        if (database == null || txMgr == null) {
            return;
        }
        try {
            txMgr.write(connection -> {
                database.execute(connection, """
                        CREATE TABLE IF NOT EXISTS user_shares (
                            id           VARCHAR(36)  PRIMARY KEY,
                            user_id      VARCHAR(128) NOT NULL UNIQUE,
                            token        VARCHAR(64)  NOT NULL UNIQUE,
                            display_name VARCHAR(128),
                            created_at   TIMESTAMP    NOT NULL DEFAULT NOW()
                        )
                        """, b -> {});
                return null;
            });
        } catch (final RuntimeException e) {
            log.log(Level.WARNING, "Unable to auto-create user_shares table", e);
        }
    }

    public Optional<UserShareEntity> findByUserId(final String userId) {
        return txMgr.read(connection ->
                database.query(connection, UserShareEntity.class,
                                "SELECT * FROM user_shares WHERE user_id = ?",
                                b -> b.bind(userId))
                        .stream().findFirst());
    }

    public Optional<UserShareEntity> findByToken(final String token) {
        return txMgr.read(connection ->
                database.query(connection, UserShareEntity.class,
                                "SELECT * FROM user_shares WHERE token = ?",
                                b -> b.bind(token))
                        .stream().findFirst());
    }

    public UserShareEntity save(final UserShareEntity entity) {
        return txMgr.write(connection -> database.insert(connection, entity));
    }

    public void deleteByUserId(final String userId) {
        txMgr.write(connection -> {
            database.execute(connection, "DELETE FROM user_shares WHERE user_id = ?", b -> b.bind(userId));
            return null;
        });
    }
}
