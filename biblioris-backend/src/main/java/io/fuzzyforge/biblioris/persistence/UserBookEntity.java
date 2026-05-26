package io.fuzzyforge.biblioris.persistence;

import io.yupiik.fusion.framework.build.api.json.JsonModel;
import java.time.LocalDateTime;

@JsonModel
public record UserBook(
        String id,
        String bookId,
        String status,        // TO_READ, READING, READ
        Integer rating,       // 1-5
        String review,
        LocalDateTime addedAt
) {}    