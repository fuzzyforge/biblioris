<div align="center">

<img src="katalog-web/public/icon.svg" alt="Katalog Logo" width="88" height="88" />

# Katalog

**Self-hosted, open-source personal library manager for books, graphic novels (BD), comics, CDs & vinyl records.**

*Fast & lightweight — powered by [Yupiik Fusion](https://www.yupiik.io/fusion/) & [Apache Camel](https://camel.apache.org/)*

<p>
  <strong>🇬🇧 English</strong> &nbsp;·&nbsp; <a href="README.fr.md">🇫🇷 Français</a>
</p>

<p>
  <a href="https://github.com/fuzzyforge/katalog/releases"><img src="https://img.shields.io/github/v/release/fuzzyforge/katalog?style=flat-square&color=f59e0b&label=Release" alt="Latest Release" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-f59e0b?style=flat-square&logo=apache&logoColor=white" alt="Apache 2.0 License" /></a>
  <a href="https://github.com/fuzzyforge/katalog/actions/workflows/docker.yml"><img src="https://img.shields.io/github/actions/workflow/status/fuzzyforge/katalog/docker.yml?style=flat-square&logo=docker&label=Docker%20CI" alt="Docker CI" /></a>
  <a href="https://katalog.fuzzyforge.org/"><img src="https://img.shields.io/github/actions/workflow/status/fuzzyforge/katalog/docs.yml?style=flat-square&logo=githubpages&label=Docs" alt="Documentation" /></a>
  <a href="https://github.com/orgs/fuzzyforge/packages"><img src="https://img.shields.io/badge/GHCR-amd64%20%7C%20arm64-38bdf8?style=flat-square&logo=github&logoColor=white" alt="Multi-arch GHCR" /></a>
</p>

<p>
  📖 <strong><a href="https://katalog.fuzzyforge.org/">Read the Full Documentation (EN)</a></strong> &nbsp;·&nbsp;
  <a href="https://katalog.fuzzyforge.org/fr/">Documentation (FR)</a> &nbsp;·&nbsp;
  <a href="https://katalog.fuzzyforge.org/user-guide.html">User Guide</a> &nbsp;·&nbsp;
  <a href="https://katalog.fuzzyforge.org/deployment-pi.html">Self-Hosting Guide</a>
</p>

<br />

<img src="katalog-doc/src/main/minisite/assets/images/screenshot-library.png" alt="Katalog Library Screenshot" width="880" />

</div>

---

## ✨ Features

- **📚 Multi-media catalog** — Books, graphic novels (BD), comics, CDs, and vinyls with covers, tags/genres, summaries, reading/listening status, 5-star ratings, personal reviews, collection stats, sorting, and wishlist.
- **🔎 Multi-criteria progressive search & live autocomplete** — Discover and add media by title, author/artist, publication year, genre/tag, language, or media type across **Apple Books / iTunes**, **BnF SRU**, **Google Books**, **Open Library**, and **MusicBrainz**, with live type-ahead suggestions, progressive per-source streaming, HD cover cards, clickable genre tags, full summary preview, and 1-click add to Library or Wishlist.
- **📷 Built-in barcode scanner & Shop Mode** — Live camera scanning directly in the PWA ([html5-qrcode](https://github.com/mebjas/html5-qrcode)), manual barcode lookup, direct custom entry, and an instant **Shop / Record Store Mode** (anti-duplicate check against your library, wishlist, and other members on the same instance).
- **📍 Physical locations & loan tracking** — Tag where each item lives on your shelves (with autocomplete & location filter) and track who you lent a book or vinyl to (with elapsed days badge, 30-day overdue highlight, and 1-click return).
- **🧩 Series completion & missing-volume detector** — Automatic series grouping with progress bars, highlighted missing volumes (`#3 missing` → 1-click search & add), and a **Surprise Me** picker to break decision paralysis on your backlog.
- **🎧 Cross-media collections & Book+Vinyl pairings** — Group books, BD, CDs, and vinyls into shared mood collections and get automatic cross-media pairing suggestions from your own library right inside each item's detail view.
- **🎁 Anti-Spoiler shareable Wishlist** — Generate a revocable public link (`/share/<token>`, no login required) so friends and family can reserve gifts without duplicates — while keeping every reservation hidden from the owner.
- **🐪 Automatic multi-source enrichment ([Apache Camel 4.24](https://camel.apache.org/))** :
  - **ISBN (books, BD, comics)** : [BnF SRU](https://www.bnf.fr/fr/api-et-jeux-de-donnees) → [Open Library](https://openlibrary.org/developers/api) → [Google Books](https://developers.google.com/books)
  - **EAN / UPC (CDs, vinyls)** : [MusicBrainz](https://musicbrainz.org/doc/MusicBrainz_API) *(1 req/s throttling + [Cover Art Archive](https://coverartarchive.org/))* → [Discogs](https://www.discogs.com/developers)
  - **Pluggable custom sources (`sources.json`)** : add any external JSON API via `KATALOG_CUSTOM_SOURCES_FILE` (dynamic Camel routes, per-source rate limiting, `${ENV_VAR}` secrets, field path mapping — see [`deploy/pi/sources.example.json`](deploy/pi/sources.example.json))
- **📱 Installable PWA** — Single responsive web app for mobile and desktop, installable on your home screen with automatic background updates.
- **🔐 OIDC SSO & Biometrics (Passkeys)** — IdP-agnostic [OpenID Connect](https://openid.net/developers/how-connect-works/) (`PKCE S256` + `RS256`/JWKS), ready for **[Pocket ID v3](https://pocket-id.org/)** or **[Keycloak 26.1](https://www.keycloak.org/)**.
- **⚡ Fast & ultra-lightweight** — Powered by **[Yupiik Fusion 1.3](https://www.yupiik.io/fusion/)** (compile-time DI, ~2s startup): the full 5-container production stack runs comfortably on a **Raspberry Pi 3 B+ (1 GB RAM)** in ~488 MB total RAM.

---

## 🛠️ Tech Stack

<p>
  <a href="https://adoptium.net/"><img src="https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white" alt="Java 21" /></a>
  <a href="https://www.yupiik.io/fusion/"><img src="https://img.shields.io/badge/Yupiik_Fusion-1.3-18181b?style=flat-square&logo=java&logoColor=fbbf24" alt="Yupiik Fusion" /></a>
  <a href="https://camel.apache.org/"><img src="https://img.shields.io/badge/Apache_Camel-4.24_LTS-D22128?style=flat-square&logo=apache&logoColor=white" alt="Apache Camel" /></a>
  <a href="https://www.postgresql.org/"><img src="https://img.shields.io/badge/PostgreSQL-16-4169E1?style=flat-square&logo=postgresql&logoColor=white" alt="PostgreSQL 16" /></a>
  <a href="https://react.dev/"><img src="https://img.shields.io/badge/React-19-20232A?style=flat-square&logo=react&logoColor=61DAFB" alt="React 19" /></a>
  <a href="https://www.typescriptlang.org/"><img src="https://img.shields.io/badge/TypeScript-5-3178C6?style=flat-square&logo=typescript&logoColor=white" alt="TypeScript" /></a>
  <a href="https://vite.dev/"><img src="https://img.shields.io/badge/Vite-6_PWA-646CFF?style=flat-square&logo=vite&logoColor=white" alt="Vite 6" /></a>
</p>

<p>
  <a href="https://pocket-id.org/"><img src="https://img.shields.io/badge/Pocket_ID-v3_Passkeys-a78bfa?style=flat-square&logo=passkey&logoColor=white" alt="Pocket ID" /></a>
  <a href="https://www.keycloak.org/"><img src="https://img.shields.io/badge/Keycloak-26.1-4D4D4D?style=flat-square&logo=keycloak&logoColor=white" alt="Keycloak" /></a>
  <a href="https://docs.docker.com/compose/"><img src="https://img.shields.io/badge/Docker-Multi--Arch-2496ED?style=flat-square&logo=docker&logoColor=white" alt="Docker" /></a>
  <a href="https://caddyserver.com/"><img src="https://img.shields.io/badge/Caddy-Auto_HTTPS-00ADD8?style=flat-square&logo=caddy&logoColor=white" alt="Caddy" /></a>
  <a href="https://github.com/GoogleContainerTools/jib"><img src="https://img.shields.io/badge/Jib-OCI_Builds-38bdf8?style=flat-square&logo=googlecloud&logoColor=white" alt="Jib" /></a>
  <a href="https://www.yupiik.io/tools-maven-plugin/"><img src="https://img.shields.io/badge/Yupiik_Minisite-AsciiDoc-f59e0b?style=flat-square&logo=asciidoctor&logoColor=white" alt="Yupiik Minisite" /></a>
</p>

---

## 🏗️ Architecture

```mermaid
flowchart LR
    PWA["📱 React / Vite PWA\n(Camera Scanner + OIDC PKCE)"] -->|"/api/*"| BACK["⚡ Java 21 Backend\nYupiik Fusion 1.3 + Apache Camel 4.24"]
    BACK --> PG[("🐘 PostgreSQL 16")]
    BACK -. "JWKS / RS256" .-> IDP["🔐 OIDC SSO\nPocket ID v3 / Keycloak 26.1"]
    PWA -. "Passkeys / PKCE" .-> IDP
    BACK -->|"ISBN"| BOOKS["📚 BnF SRU → Open Library → Google Books"]
    BACK -->|"EAN / UPC"| MUSIC["🎵 MusicBrainz → Discogs"]
```

---

## 📁 Repository Layout

| Directory | Description |
| --- | --- |
| [`katalog-backend/`](katalog-backend/) | Java 21 REST API (**[Yupiik Fusion 1.3](https://www.yupiik.io/fusion/)**), **[Apache Camel](https://camel.apache.org/)** enrichment routes, OIDC JWT validation, **[PostgreSQL](https://www.postgresql.org/)** persistence, OCI builds via **[Jib](https://github.com/GoogleContainerTools/jib)** |
| [`katalog-web/`](katalog-web/) | **[React 19](https://react.dev/) + [TypeScript](https://www.typescriptlang.org/) + [Vite 6](https://vite.dev/)** PWA, [html5-qrcode](https://github.com/mebjas/html5-qrcode) camera scanner, OIDC PKCE client |
| [`katalog-doc/`](katalog-doc/) | Bilingual (EN / FR) [AsciiDoc](https://asciidoc.org/) documentation built with **[Yupiik Tools Maven Plugin (`minisite`)](https://www.yupiik.io/tools-maven-plugin/)** and published to [GitHub Pages](https://pages.github.com/) |
| [`demo/`](demo/) | Turnkey local [Docker Compose](https://docs.docker.com/compose/) stack with **[Keycloak 26.1](https://www.keycloak.org/)** (`fuzzyforge` theme + Passkeys) |
| [`deploy/pi/`](deploy/pi/) | Production ARM64/AMD64 stack with **[Pocket ID v3](https://pocket-id.org/)**, **[Caddy](https://caddyserver.com/)** (auto [Let's Encrypt](https://letsencrypt.org/)) or **[Cloudflare Tunnel](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/)**, plus zero-data-loss `update.sh` |

---

## 🚀 Quick Start

### Local Demo Stack

Prerequisites: **JDK 21**, **Maven 3.9+**, **Docker & Docker Compose**.

```bash
# 1. Build the backend Docker image
mvn -f katalog-backend/pom.xml clean package jib:dockerBuild

# 2. Start the demo stack (PostgreSQL + Keycloak + Backend + PWA)
docker compose -f demo/docker-compose.yml up -d --build
```

| Service | Local URL | Notes |
| --- | --- | --- |
| **Katalog PWA** | `http://localhost:3000` | Demo user: `loris` / `katalog` (or self-register with Passkey) |
| **Keycloak SSO** | `http://localhost:8185` | Pre-configured `katalog` realm with `fuzzyforge` theme |
| **Backend API** | `http://localhost:8088/api` | Protected by OIDC Bearer JWT |

> [!TIP]
> To self-host in production (Raspberry Pi 3 B+, home server, or VPS) using the multi-arch `ghcr.io/fuzzyforge/katalog-{backend,web}:latest` images, follow the **[Self-Hosting & Raspberry Pi Guide](https://katalog.fuzzyforge.org/deployment-pi.html)**.

---

## 🧪 Development & Tests

```bash
# Backend unit tests (Apache Camel lookup routes + OIDC JWT validation)
mvn -f katalog-backend/pom.xml test

# PWA TypeScript check & production build
cd katalog-web && npm ci && npm run build

# Live local preview of the Yupiik Minisite documentation (http://localhost:4200)
mvn -f katalog-doc/pom.xml yupiik-tools:serve-minisite
```

---

## 🤝 Contributing

Contributions are warmly welcome! Please review:
- 📘 [Contributing Guide](CONTRIBUTING.md)
- 💬 [Code of Conduct](CODE_OF_CONDUCT.md)
- 🛡️ [Security Policy](SECURITY.md)

## 📄 License

Distributed under the **Apache License 2.0** — see [LICENSE](LICENSE) for details.
