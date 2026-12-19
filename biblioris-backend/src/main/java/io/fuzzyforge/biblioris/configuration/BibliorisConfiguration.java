package io.fuzzyforge.biblioris.configuration;

import io.yupiik.fusion.framework.build.api.configuration.Property;
import io.yupiik.fusion.framework.build.api.configuration.RootConfiguration;

@RootConfiguration("biblioris")
public record BibliorisConfiguration(
        @Property(defaultValue = "\"\"", documentation = "Clé API Google Books (optionnelle).")
        String googleBooksApiKey,
        @Property(defaultValue = "\"\"", documentation = "Token personnel Discogs (optionnel, utile pour les vinyles).")
        String discogsToken,
        @Property(defaultValue = "\"https://catalogue.bnf.fr\"", documentation = "URL de base de l'API SRU BnF.")
        String bnfSruBaseUrl,
        @Property(defaultValue = "\"https://openlibrary.org\"", documentation = "URL de base d'Open Library.")
        String openLibraryBaseUrl,
        @Property(defaultValue = "\"https://www.googleapis.com\"", documentation = "URL de base de Google Books.")
        String googleBooksBaseUrl,
        @Property(defaultValue = "\"https://musicbrainz.org\"", documentation = "URL de base de MusicBrainz.")
        String musicBrainzBaseUrl,
        @Property(defaultValue = "\"https://coverartarchive.org\"", documentation = "URL de base de Cover Art Archive.")
        String coverArtArchiveBaseUrl,
        @Property(defaultValue = "\"https://api.discogs.com\"", documentation = "URL de base de Discogs.")
        String discogsBaseUrl,
        @Property(defaultValue = "false", documentation = "Active l'authentification OIDC JWT.")
        boolean oidcEnabled,
        @Property(defaultValue = "\"\"", documentation = "URL de l'issuer OIDC (ex. http://localhost:8180/realms/biblioris).")
        String oidcIssuer,
        @Property(defaultValue = "\"\"", documentation = "URL JWKS (optionnelle, déduite de l'issuer si vide).")
        String oidcJwksUri,
        @Property(defaultValue = "\"biblioris-web\"", documentation = "Client ID OIDC exposé à la PWA.")
        String oidcClientId
) {}
