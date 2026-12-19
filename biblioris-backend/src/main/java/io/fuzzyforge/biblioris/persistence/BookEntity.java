package io.fuzzyforge.biblioris.persistence;

import io.fuzzyforge.biblioris.model.Book;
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
        @Column(name = "source") String source
) {
    @OnInsert
    public BookEntity onInsert() {
        return id() == null
                ? new BookEntity(UUID.randomUUID().toString(), isbn, title,
                author, publisher, coverUrl, type, publicationYear, series, volume, source)
                : this;
    }

    public static BookEntity from(final Book book) {
        return new BookEntity(null, book.isbn(), book.title(), book.author(),
                book.publisher(), book.coverUrl(), book.type(), book.publicationYear(),
                book.series(), book.volume(), book.source());
    }

    public Book toBook() {
        return new Book(id, isbn, title, author, publisher, coverUrl, type, publicationYear, series, volume, source);
    }
}
