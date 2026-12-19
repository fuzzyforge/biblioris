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

import io.fuzzyforge.katalog.model.Book;
import io.yupiik.fusion.framework.build.api.json.JsonModel;
import io.yupiik.fusion.framework.build.api.persistence.Column;
import io.yupiik.fusion.framework.build.api.persistence.Id;
import io.yupiik.fusion.framework.build.api.persistence.OnInsert;
import io.yupiik.fusion.framework.build.api.persistence.Table;

import java.util.UUID;

@Table("books")
@JsonModel
public record BookEntity(
        @Id String id,
        @Column(name = "isbn") String isbn,
        @Column(name = "title") String title,
        @Column(name = "author") String author,
        @Column(name = "publisher") String publisher,
        @Column(name = "cover_url") String coverUrl,
        @Column(name = "type") String type,
        @Column(name = "publication_year") int publicationYear,
        @Column(name = "series") String series,
        @Column(name = "volume") String volume,
        @Column(name = "source") String source,
        @Column(name = "summary") String summary,
        @Column(name = "tags") String tags
) {
    @OnInsert
    public BookEntity onInsert() {
        return id() == null
                ? new BookEntity(UUID.randomUUID().toString(), isbn, title,
                author, publisher, coverUrl, type, publicationYear, series, volume, source, summary, tags)
                : this;
    }

    public static BookEntity from(final Book book) {
        return new BookEntity(null, book.isbn(), book.title(), book.author(),
                book.publisher(), book.coverUrl(), book.type(), book.publicationYear(),
                book.series(), book.volume(), book.source(), book.summary(), book.tags());
    }

    public Book toBook() {
        return new Book(id, isbn, title, author, publisher, coverUrl, type, publicationYear, series, volume, source, summary, tags);
    }
}
