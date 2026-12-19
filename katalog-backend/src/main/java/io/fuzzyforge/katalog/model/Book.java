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

package io.fuzzyforge.katalog.model;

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
        String source,
        String summary,
        String tags
) {
    public Book(
            final String id,
            final String isbn,
            final String title,
            final String author,
            final String publisher,
            final String coverUrl,
            final String type,
            final int publicationYear,
            final String series,
            final String volume,
            final String source) {
        this(id, isbn, title, author, publisher, coverUrl, type, publicationYear, series, volume, source, null, null);
    }
}
