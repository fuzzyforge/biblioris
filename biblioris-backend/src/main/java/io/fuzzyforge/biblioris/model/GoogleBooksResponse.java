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