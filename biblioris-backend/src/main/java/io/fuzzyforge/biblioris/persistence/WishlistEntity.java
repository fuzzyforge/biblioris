package io.fuzzyforge.biblioris.persistence;

import io.yupiik.fusion.framework.build.api.persistence.Column;
import io.yupiik.fusion.framework.build.api.persistence.Id;
import io.yupiik.fusion.framework.build.api.persistence.OnInsert;
import io.yupiik.fusion.framework.build.api.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Table("wishlist")
public record WishlistEntity(
        @Id String id,
        @Column(name = "user_id") String userId,
        @Column(name = "book_id") String bookId,
        @Column(name = "added_at") LocalDateTime addedAt
) {
    @OnInsert
    public WishlistEntity onInsert() {
        return id() == null
                ? new WishlistEntity(
                UUID.randomUUID().toString(),
                userId != null && !userId.isBlank() ? userId : "local",
                bookId,
                addedAt != null ? addedAt : LocalDateTime.now())
                : this;
    }
}
