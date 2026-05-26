package io.fuzzyforge.biblioris.model;

import io.yupiik.fusion.framework.build.api.json.JsonModel;
import java.time.LocalDateTime;

@JsonModel
public record WishlistItem(
        String id,
        String bookId,
        LocalDateTime addedAt
) {}