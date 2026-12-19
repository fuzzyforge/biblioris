# Biblioris

> [🇬🇧 English](README.md) · **🇫🇷 Français**

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Docker CI](https://github.com/fuzzyforge/biblioris/actions/workflows/docker.yml/badge.svg)](https://github.com/fuzzyforge/biblioris/actions/workflows/docker.yml)
[![Docs](https://github.com/fuzzyforge/biblioris/actions/workflows/docs.yml/badge.svg)](https://fuzzyforge.github.io/biblioris/)

**Biblioris** est une application open source et auto-hébergeable de gestion de bibliothèque personnelle multi-médias : **livres, BD, comics, CD et vinyles**.

📖 **Documentation complète** : **[fuzzyforge.github.io/biblioris](https://fuzzyforge.github.io/biblioris/)**

---

## Fonctionnalités

- **Multi-médias** : livres, bandes dessinées, comics, CD et vinyles (titre, auteur/artiste, éditeur/label, série, tome, couverture, statut de lecture/écoute, note sur 5, avis, wishlist).
- **Scanner de codes-barres intégré** : scan caméra directement depuis la PWA ([html5-qrcode](https://github.com/mebjas/html5-qrcode)) ou saisie manuelle.
- **Enrichissement automatique multi-sources ([Apache Camel 4.24](https://camel.apache.org/))** :
  - **ISBN (livres, BD, comics)** : [BnF SRU](https://www.bnf.fr/fr/api-et-jeux-de-donnees) → [Open Library](https://openlibrary.org/developers/api) → [Google Books](https://developers.google.com/books)
  - **EAN / UPC (CD, vinyles)** : [MusicBrainz](https://musicbrainz.org/doc/MusicBrainz_API) (throttling 1 req/s + [Cover Art Archive](https://coverartarchive.org/)) → [Discogs](https://www.discogs.com/developers)
- **PWA installable** : une seule interface responsive (mobile & desktop) sans store, installable sur l'écran d'accueil.
- **SSO [OIDC](https://openid.net/developers/how-connect-works/) & Biométrie ([Passkeys](https://webauthn.io/))** : authentification standard OpenID Connect (PKCE `S256` + validation JWT `RS256`/JWKS), compatible avec **[Pocket ID v3](https://pocket-id.org/)** (léger, natif Passkeys) ou **[Keycloak 26.1](https://www.keycloak.org/)**.
- **Rapide & ultra-léger** (grâce à **[Yupiik Fusion](https://www.yupiik.io/fusion/)**) : injection de dépendances à la compilation, démarrage quasi instantané (~2 s) et très faible empreinte mémoire — toute la stack de 5 conteneurs tourne confortablement sur un **Raspberry Pi 3 B+ (1 Go RAM)** en ARM64 (~488 Mo RAM au total).

---

## Architecture

```mermaid
flowchart LR
    PWA["PWA React / Vite\n(Scanner caméra + OIDC PKCE)"] -->|"/api/*"| BACK["Backend Java 21\nYupiik Fusion + Apache Camel 4.24"]
    BACK --> PG[("PostgreSQL 16")]
    BACK -. "JWKS / RS256" .-> IDP["SSO OIDC\nPocket ID v3 / Keycloak 26.1"]
    PWA -. "Passkeys / PKCE" .-> IDP
    BACK -->|"ISBN"| BOOKS["BnF SRU → Open Library → Google Books"]
    BACK -->|"EAN / UPC"| MUSIC["MusicBrainz → Discogs"]
```

---

## Structure du dépôt

| Dossier | Rôle |
| --- | --- |
| [`biblioris-backend/`](biblioris-backend/) | API REST Java 21 (**[Yupiik Fusion](https://www.yupiik.io/fusion/)**), routes d'enrichissement **[Apache Camel](https://camel.apache.org/)**, validation OIDC JWT, persistance **[PostgreSQL](https://www.postgresql.org/)**, build OCI via **[Jib](https://github.com/GoogleContainerTools/jib)** |
| [`biblioris-web/`](biblioris-web/) | PWA **[React 19](https://react.dev/) + [TypeScript](https://www.typescriptlang.org/) + [Vite 6](https://vite.dev/)**, scanner caméra [html5-qrcode](https://github.com/mebjas/html5-qrcode), client OIDC PKCE |
| [`biblioris-doc/`](biblioris-doc/) | Documentation [AsciiDoc](https://asciidoc.org/) générée avec **[Yupiik Tools Maven Plugin (`minisite`)](https://www.yupiik.io/tools-maven-plugin/)** et publiée sur [GitHub Pages](https://pages.github.com/) |
| [`demo/`](demo/) | Stack [Docker Compose](https://docs.docker.com/compose/) locale clé en main avec **[Keycloak 26.1](https://www.keycloak.org/)** (thème `fuzzyforge` + Passkeys) |
| [`deploy/pi/`](deploy/pi/) | Stack de production ARM64/AMD64 avec **[Pocket ID v3](https://pocket-id.org/)** + **[Caddy](https://caddyserver.com/)** (HTTPS [Let's Encrypt](https://letsencrypt.org/)) ou **[Cloudflare Tunnel](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/)** |

---

## Démarrage rapide (local)

Prérequis : JDK 21, Maven 3.9+, Docker & Docker Compose.

```bash
# 1. Construire l'image Docker du backend
mvn -f biblioris-backend/pom.xml clean package jib:dockerBuild

# 2. Lancer la stack de démo (PostgreSQL + Keycloak + Backend + PWA)
docker compose -f demo/docker-compose.yml up -d --build
```

- **PWA Biblioris** : `http://localhost:3000` (compte de démo : `loris` / `biblioris`, ou création de compte libre avec Passkey)
- **Keycloak SSO** : `http://localhost:8185`
- **API Backend** : `http://localhost:8088/api`

Pour déployer en production (Raspberry Pi 3 B+ / serveur maison / VPS) avec les images multi-arch `ghcr.io/fuzzyforge/biblioris-{backend,web}:latest`, voir le [guide de déploiement](deploy/pi/README.md) ou la [documentation en ligne](https://fuzzyforge.github.io/biblioris/deployment-pi.html).

---

## Développement & Tests

```bash
# Tests unitaires backend (routes Camel + validation OIDC)
mvn -f biblioris-backend/pom.xml test

# Build & vérification TypeScript de la PWA
cd biblioris-web && npm ci && npm run build

# Prévisualisation locale de la documentation (http://localhost:4200)
mvn -f biblioris-doc/pom.xml yupiik-tools:serve-minisite
```

---

## Contribuer

Les contributions sont les bienvenues ! Consultez :
- [Guide de contribution](CONTRIBUTING.md)
- [Code de conduite](CODE_OF_CONDUCT.md)
- [Politique de sécurité](SECURITY.md)

## Licence

Distribué sous licence **Apache License 2.0** — voir le fichier [LICENSE](LICENSE).
