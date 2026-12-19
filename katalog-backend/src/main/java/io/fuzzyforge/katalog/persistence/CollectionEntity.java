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

@Table("collections")
public record CollectionEntity(
        @Id String id,
        @Column(name = "user_id") String userId,
        @Column(name = "name") String name,
        @Column(name = "description") String description,
        @Column(name = "accent_color") String accentColor,
        @Column(name = "created_at") LocalDateTime createdAt
) {
    @OnInsert
    public CollectionEntity onInsert() {
        return id() == null
                ? new CollectionEntity(
                UUID.randomUUID().toString(),
                userId != null && !userId.isBlank() ? userId : "local",
                name,
                description,
                accentColor != null && !accentColor.isBlank() ? accentColor : "violet",
                createdAt != null ? createdAt : LocalDateTime.now())
                : this;
    }
}
