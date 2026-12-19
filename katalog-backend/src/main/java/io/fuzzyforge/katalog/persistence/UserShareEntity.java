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

package io.fuzzyforge.katalog.persistence;

import io.yupiik.fusion.framework.build.api.persistence.Column;
import io.yupiik.fusion.framework.build.api.persistence.Id;
import io.yupiik.fusion.framework.build.api.persistence.OnInsert;
import io.yupiik.fusion.framework.build.api.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("user_shares")
public record UserShareEntity(
        @Id String id,
        @Column(name = "user_id") String userId,
        @Column(name = "token") String token,
        @Column(name = "display_name") String displayName,
        @Column(name = "created_at") LocalDateTime createdAt
) {
    @OnInsert
    public UserShareEntity onInsert() {
        return id() == null
                ? new UserShareEntity(
                UUID.randomUUID().toString(),
                userId != null && !userId.isBlank() ? userId : "local",
                token != null && !token.isBlank() ? token : UUID.randomUUID().toString().replace("-", ""),
                displayName,
                createdAt != null ? createdAt : LocalDateTime.now())
                : this;
    }
}
