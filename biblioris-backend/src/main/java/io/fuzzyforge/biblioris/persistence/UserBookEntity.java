package io.fuzzyforge.biblioris.persistence;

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
        @Column(name = "added_at") LocalDateTime addedAt
) {
    @OnInsert
    public UserBookEntity onInsert() {
        return id() == null
                ? new UserBookEntity(
                UUID.randomUUID().toString(),
                userId != null && !userId.isBlank() ? userId : "local",
                bookId, status, rating, review,
                addedAt != null ? addedAt : LocalDateTime.now())
                : this;
    }
}
