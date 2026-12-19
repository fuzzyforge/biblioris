# Biblioris

> **🇬🇧 English** · [🇫🇷 Français](README.fr.md)

[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Docker CI](https://github.com/fuzzyforge/biblioris/actions/workflows/docker.yml/badge.svg)](https://github.com/fuzzyforge/biblioris/actions/workflows/docker.yml)
[![Docs](https://github.com/fuzzyforge/biblioris/actions/workflows/docs.yml/badge.svg)](https://fuzzyforge.github.io/biblioris/)

**Biblioris** is an open-source, self-hosted personal library manager for **books, graphic novels (BD), comics, CDs, and vinyl records**.

📖 **Full Documentation**: **[fuzzyforge.github.io/biblioris](https://fuzzyforge.github.io/biblioris/)** ([Version française](https://fuzzyforge.github.io/biblioris/fr/))

---

## Features

- **Multi-media catalog**: books, BD, comics, CDs, and vinyls (title, author/artist, publisher/label, series, volume, cover art, reading/listening status, 5-star rating, personal review, wishlist).
- **Built-in barcode scanner**: live camera scanning directly in the PWA ([html5-qrcode](https://github.com/mebjas/html5-qrcode)) or manual barcode/form entry.
- **Automatic multi-source metadata enrichment ([Apache Camel 4.24](https://camel.apache.org/))**:
  - **ISBN (books, BD, comics)**: [BnF SRU](https://www.bnf.fr/fr/api-et-jeux-de-donnees) → [Open Library](https://openlibrary.org/developers/api) → [Google Books](https://developers.google.com/books)
  - **EAN / UPC (CDs, vinyls)**: [MusicBrainz](https://musicbrainz.org/doc/MusicBrainz_API) (1 req/s throttling + [Cover Art Archive](https://coverartarchive.org/)) → [Discogs](https://www.discogs.com/developers)
- **Installable PWA**: single responsive web app (mobile & desktop) with no app store required.
- **SSO [OIDC](https://openid.net/developers/how-connect-works/) & Biometrics ([Passkeys](https://webauthn.io/))**: standard OpenID Connect (PKCE `S256` + `RS256`/JWKS validation), IdP-agnostic — works out of the box with **[Pocket ID v3](https://pocket-id.org/)** (lightweight, Passkey-native) or **[Keycloak 26.1](https://www.keycloak.org/)**.
- **Fast & lightweight** (powered by **[Yupiik Fusion](https://www.yupiik.io/fusion/)**): compile-time dependency injection with near-instant startup (~2s) and tiny memory footprint — the entire 5-container stack runs comfortably on a **Raspberry Pi 3 B+ (1 GB RAM)** on ARM64 (~488 MB total RAM).

---

## Architecture

```mermaid
flowchart LR
    PWA["React / Vite PWA\n(Camera Scanner + OIDC PKCE)"] -->|"/api/*"| BACK["Java 21 Backend\nYupiik Fusion + Apache Camel 4.24"]
    BACK --> PG[("PostgreSQL 16")]
    BACK -. "JWKS / RS256" .-> IDP["OIDC SSO\nPocket ID v3 / Keycloak 26.1"]
    PWA -. "Passkeys / PKCE" .-> IDP
    BACK -->|"ISBN"| BOOKS["BnF SRU → Open Library → Google Books"]
    BACK -->|"EAN / UPC"| MUSIC["MusicBrainz → Discogs"]
```

---

## Repository Layout

| Directory | Purpose |
| --- | --- |
| [`biblioris-backend/`](biblioris-backend/) | Java 21 REST API (**[Yupiik Fusion 1.3](https://www.yupiik.io/fusion/)**), **[Apache Camel](https://camel.apache.org/)** enrichment routes, OIDC JWT validation, **[PostgreSQL](https://www.postgresql.org/)** persistence, OCI builds via **[Jib](https://github.com/GoogleContainerTools/jib)** |
| [`biblioris-web/`](biblioris-web/) | **[React 19](https://react.dev/) + [TypeScript](https://www.typescriptlang.org/) + [Vite 6](https://vite.dev/)** PWA, [html5-qrcode](https://github.com/mebjas/html5-qrcode) camera scanner, OIDC PKCE client |
| [`biblioris-doc/`](biblioris-doc/) | Bilingual (EN / FR) [AsciiDoc](https://asciidoc.org/) documentation built with **[Yupiik Tools Maven Plugin (`minisite`)](https://www.yupiik.io/tools-maven-plugin/)** and published to [GitHub Pages](https://pages.github.com/) |
| [`demo/`](demo/) | Ready-to-run local [Docker Compose](https://docs.docker.com/compose/) stack with **[Keycloak 26.1](https://www.keycloak.org/)** (`fuzzyforge` theme + Passkeys) |
| [`deploy/pi/`](deploy/pi/) | Production ARM64/AMD64 stack with **[Pocket ID v3](https://pocket-id.org/)** + **[Caddy](https://caddyserver.com/)** (automatic [Let's Encrypt](https://letsencrypt.org/) HTTPS) or **[Cloudflare Tunnel](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/)** |

---

## Quick Start (Local)

Prerequisites: JDK 21, Maven 3.9+, Docker & Docker Compose.

```bash
# 1. Build the backend Docker image
mvn -f biblioris-backend/pom.xml clean package jib:dockerBuild

# 2. Start the demo stack (PostgreSQL + Keycloak + Backend + PWA)
docker compose -f demo/docker-compose.yml up -d --build
```

- **Biblioris PWA**: `http://localhost:3000` (demo account: `loris` / `biblioris`, or free self-registration with Passkey)
- **Keycloak SSO**: `http://localhost:8185`
- **Backend API**: `http://localhost:8088/api`

To self-host in production (Raspberry Pi 3 B+ / home server / VPS) using the multi-arch `ghcr.io/fuzzyforge/biblioris-{backend,web}:latest` images, see the [deployment guide](https://fuzzyforge.github.io/biblioris/deployment-pi.html) ([guide FR](deploy/pi/README.md)).

---

## Development & Tests

```bash
# Backend unit tests (Camel lookup routes + OIDC JWT validation)
mvn -f biblioris-backend/pom.xml test

# PWA TypeScript check & production build
cd biblioris-web && npm ci && npm run build

# Local live preview of the documentation (http://localhost:4200)
mvn -f biblioris-doc/pom.xml yupiik-tools:serve-minisite
```

---

## Contributing

Contributions are welcome! Please check:
- [Contributing Guide](CONTRIBUTING.md)
- [Code of Conduct](CODE_OF_CONDUCT.md)
- [Security Policy](SECURITY.md)

## License

Licensed under the **Apache License 2.0** — see [LICENSE](LICENSE).
