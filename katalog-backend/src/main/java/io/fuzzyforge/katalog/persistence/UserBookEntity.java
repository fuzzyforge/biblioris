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

import io.fuzzyforge.katalog.model.UserBook;
import io.yupiik.fusion.framework.build.api.json.JsonModel;
import io.yupiik.fusion.framework.build.api.persistence.Column;
import io.yupiik.fusion.framework.build.api.persistence.Id;
import io.yupiik.fusion.framework.build.api.persistence.OnInsert;
import io.yupiik.fusion.framework.build.api.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("user_books")
@JsonModel
public record UserBookEntity(
        @Id String id,
        @Column(name = "user_id") String userId,
        @Column(name = "book_id") String bookId,
        @Column(name = "status") String status,
        @Column(name = "rating") Integer rating,
        @Column(name = "review") String review,
        @Column(name = "location") String location,
        @Column(name = "loaned_to") String loanedTo,
        @Column(name = "loaned_at") LocalDateTime loanedAt,
        @Column(name = "added_at") LocalDateTime addedAt
) {
    @OnInsert
    public UserBookEntity onInsert() {
        return id() == null
                ? new UserBookEntity(
                UUID.randomUUID().toString(),
                userId != null && !userId.isBlank() ? userId : "local",
                bookId, status, rating, review, location, loanedTo, loanedAt,
                addedAt != null ? addedAt : LocalDateTime.now())
                : this;
    }

    public UserBook toModel() {
        return new UserBook(id, bookId, status, rating, review, location, loanedTo, loanedAt, addedAt);
    }
}
