package io.fuzzyforge.biblioris.model;

import io.yupiik.fusion.framework.build.api.json.JsonModel;

@JsonModel
public record Book(
        String id,
        String isbn,
        String title,
        String author,
        String publisher,
        String coverUrl,
        String type,
        int publicationYear,
        String series,
        String volume,
        String source
) {}
