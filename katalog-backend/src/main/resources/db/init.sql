CREATE TABLE IF NOT EXISTS books (
    id               VARCHAR(36)  PRIMARY KEY,
    isbn             VARCHAR(32)  NOT NULL UNIQUE,
    title            VARCHAR(255) NOT NULL,
    author           VARCHAR(255),
    publisher        VARCHAR(255),
    cover_url        VARCHAR(500),
    type             VARCHAR(20)  NOT NULL DEFAULT 'BOOK',
    publication_year INTEGER      NOT NULL DEFAULT 0,
    series           VARCHAR(255),
    volume           VARCHAR(50),
    source           VARCHAR(50),
    summary          TEXT,
    tags             TEXT
);

CREATE TABLE IF NOT EXISTS user_books (
    id          VARCHAR(36)  PRIMARY KEY,
    user_id     VARCHAR(128) NOT NULL DEFAULT 'local',
    book_id     VARCHAR(36)  NOT NULL REFERENCES books(id),
    status      VARCHAR(20)  NOT NULL DEFAULT 'TO_READ',
    rating      INTEGER      CHECK (rating BETWEEN 1 AND 5),
    review      TEXT,
    location    VARCHAR(255),
    loaned_to   VARCHAR(128),
    loaned_at   TIMESTAMP,
    added_at    TIMESTAMP    NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, book_id)
);

CREATE TABLE IF NOT EXISTS wishlist (
    id          VARCHAR(36)  PRIMARY KEY,
    user_id     VARCHAR(128) NOT NULL DEFAULT 'local',
    book_id     VARCHAR(36)  NOT NULL REFERENCES books(id),
    added_at    TIMESTAMP    NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, book_id)
);
