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

package io.fuzzyforge.katalog.configuration;

import io.yupiik.fusion.framework.build.api.configuration.Property;
import io.yupiik.fusion.framework.build.api.configuration.RootConfiguration;

@RootConfiguration("katalog")
public record KatalogConfiguration(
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
        @Property(defaultValue = "\"https://itunes.apple.com\"", documentation = "URL de base d'Apple iTunes Search API (livres & musique).")
        String itunesBaseUrl,
        @Property(defaultValue = "false", documentation = "Active l'authentification OIDC JWT.")
        boolean oidcEnabled,
        @Property(defaultValue = "\"\"", documentation = "URL de l'issuer OIDC (ex. http://localhost:8180/realms/katalog).")
        String oidcIssuer,
        @Property(defaultValue = "\"\"", documentation = "URL JWKS (optionnelle, déduite de l'issuer si vide).")
        String oidcJwksUri,
        @Property(defaultValue = "\"katalog-web\"", documentation = "Client ID OIDC exposé à la PWA.")
        String oidcClientId,
        @Property(defaultValue = "\"\"", documentation = "Chemin vers un fichier JSON déclarant des sources de données supplémentaires (lookup/recherche).")
        String customSourcesFile
) {}
