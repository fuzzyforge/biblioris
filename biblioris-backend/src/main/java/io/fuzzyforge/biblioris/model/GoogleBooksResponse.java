package io.fuzzyforge.biblioris.model;

import io.yupiik.fusion.framework.build.api.json.JsonModel;
import java.util.List;

@JsonModel
public record GoogleBooksResponse(
        int totalItems,
        List<GoogleBooksItem> items
) {
    @JsonModel
    public record GoogleBooksItem(
            String id,
            VolumeInfo volumeInfo
    ) {}

    @JsonModel
    public record VolumeInfo(
            String title,
            List<String> authors,
            String publisher,
            String publishedDate,
            String description,
            List<IndustryIdentifier> industryIdentifiers,
            ImageLinks imageLinks
    ) {}

    @JsonModel
    public record IndustryIdentifier(
            String type,
            String identifier
    ) {}

    @JsonModel
    public record ImageLinks(
            String thumbnail,
            String smallThumbnail
    ) {}
}