<div align="center">

<img src="katalog-web/public/icon.svg" alt="Logo Katalog" width="88" height="88" />

# Katalog

**Gestionnaire open source et auto-hébergeable de bibliothèque personnelle : livres, BD, comics, CD et vinyles.**

*Rapide & ultra-léger — propulsé par [Yupiik Fusion](https://www.yupiik.io/fusion/) & [Apache Camel](https://camel.apache.org/)*

<p>
  <a href="README.md">🇬🇧 English</a> &nbsp;·&nbsp; <strong>🇫🇷 Français</strong>
</p>

<p>
  <a href="https://github.com/fuzzyforge/katalog/releases"><img src="https://img.shields.io/github/v/release/fuzzyforge/katalog?style=flat-square&color=f59e0b&label=Release" alt="Dernière release" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-f59e0b?style=flat-square&logo=apache&logoColor=white" alt="Licence Apache 2.0" /></a>
  <a href="https://github.com/fuzzyforge/katalog/actions/workflows/docker.yml"><img src="https://img.shields.io/github/actions/workflow/status/fuzzyforge/katalog/docker.yml?style=flat-square&logo=docker&label=Docker%20CI" alt="Docker CI" /></a>
  <a href="https://katalog.fuzzyforge.org/fr/"><img src="https://img.shields.io/github/actions/workflow/status/fuzzyforge/katalog/docs.yml?style=flat-square&logo=githubpages&label=Docs" alt="Documentation" /></a>
  <a href="https://github.com/orgs/fuzzyforge/packages"><img src="https://img.shields.io/badge/GHCR-amd64%20%7C%20arm64-38bdf8?style=flat-square&logo=github&logoColor=white" alt="Multi-arch GHCR" /></a>
</p>

<p>
  📖 <strong><a href="https://katalog.fuzzyforge.org/fr/">Lire la documentation complète (FR)</a></strong> &nbsp;·&nbsp;
  <a href="https://katalog.fuzzyforge.org/">Documentation (EN)</a> &nbsp;·&nbsp;
  <a href="https://katalog.fuzzyforge.org/fr/user-guide.html">Guide Utilisateur</a> &nbsp;·&nbsp;
  <a href="https://katalog.fuzzyforge.org/fr/deployment-pi.html">Guide d'auto-hébergement</a>
</p>

<br />

<img src="katalog-doc/src/main/minisite/assets/images/screenshot-library.png" alt="Aperçu de la bibliothèque Katalog" width="880" />

</div>

---

## ✨ Fonctionnalités

- **📚 Catalogue multi-médias** — Livres, bandes dessinées, comics, CD et vinyles avec couvertures, tags/genres, résumés, statuts de lecture/écoute, notes sur 5, avis personnels, statistiques de collection, tri et wishlist.
- **🔎 Recherche multi-critères progressive & auto-complétion en direct** — Cherchez et ajoutez des médias par titre, auteur/artiste, année, genre/tag, langue ou type de média via **Apple Books / iTunes**, **BnF SRU**, **Google Books**, **Open Library** et **MusicBrainz**, avec suggestions en direct pendant la frappe, affichage progressif par source, couvertures HD, tags cliquables, aperçu du résumé complet et ajout en 1 clic à la bibliothèque ou à la wishlist.
- **📷 Scanner de codes-barres & Mode Magasin** — Scan caméra en direct depuis la PWA ([html5-qrcode](https://github.com/mebjas/html5-qrcode)), recherche par code-barres, ajout manuel direct et **Mode Magasin / Disquaire** instantané (anti-doublon sur ta biblio, ta wishlist et les autres membres de l'instance).
- **📍 Emplacements physiques & suivi de prêts** — Note où est rangé chaque exemplaire (autocomplétion + filtre par étagère) et suis tes prêts (badge sur la couverture avec nombre de jours, alerte à 30 jours et retour en 1 clic).
- **🧩 Suivi de séries, tomes manquants & « Surprends-moi »** — Regroupement automatique des séries avec barre de complétion, mise en évidence des trous (`#3 manquant` → recherche en 1 clic) et tirage aléatoire **Surprends-moi** pour choisir quoi lire ou écouter ce soir.
- **🎧 Ambiances Cross-Média & accords Livre + Vinyle** — Crée des collections transversales mêlant livres, BD, CD et vinyles, et découvre dans chaque fiche des suggestions automatiques d'accords tirées de ta propre bibliothèque.
- **🎁 Wishlist partageable « Anti-Spoiler »** — Génère un lien public révocable (`/share/<token>`, sans compte requis) pour que tes proches puissent réserver un cadeau sans doublon, tout en gardant la surprise intacte pour toi.
- **🐪 Enrichissement automatique multi-sources ([Apache Camel 4.24](https://camel.apache.org/))** :
  - **ISBN (livres, BD, comics)** : [BnF SRU](https://www.bnf.fr/fr/api-et-jeux-de-donnees) → [Open Library](https://openlibrary.org/developers/api) → [Google Books](https://developers.google.com/books)
  - **EAN / UPC (CD, vinyles)** : [MusicBrainz](https://musicbrainz.org/doc/MusicBrainz_API) *(throttling 1 req/s + [Cover Art Archive](https://coverartarchive.org/))* → [Discogs](https://www.discogs.com/developers)
  - **Sources personnalisées par configuration (`sources.json`)** : ajoute n'importe quelle API JSON via `KATALOG_CUSTOM_SOURCES_FILE` (routes Camel dynamiques, throttling par source, interpolation `${ENV_VAR}`, mapping des champs — voir [`deploy/pi/sources.example.json`](deploy/pi/sources.example.json))
- **📱 PWA installable** — Une seule application responsive pour mobile et desktop, installable sur l'écran d'accueil avec mises à jour automatiques.
- **🔐 SSO OIDC & Biométrie (Passkeys)** — Authentification standard [OpenID Connect](https://openid.net/developers/how-connect-works/) (`PKCE S256` + `RS256`/JWKS), compatible **[Pocket ID v3](https://pocket-id.org/)** ou **[Keycloak 26.1](https://www.keycloak.org/)**.
- **⚡ Rapide & ultra-léger** — Propulsé par **[Yupiik Fusion 1.3](https://www.yupiik.io/fusion/)** (injection de dépendances à la compilation, démarrage ~2 s) : toute la stack de 5 conteneurs tourne sur un **Raspberry Pi 3 B+ (1 Go RAM)** dans ~488 Mo de RAM.

---

## 🛠️ Stack technique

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
    PWA["📱 PWA React / Vite\n(Scanner caméra + OIDC PKCE)"] -->|"/api/*"| BACK["⚡ Backend Java 21\nYupiik Fusion 1.3 + Apache Camel 4.24"]
    BACK --> PG[("🐘 PostgreSQL 16")]
    BACK -. "JWKS / RS256" .-> IDP["🔐 SSO OIDC\nPocket ID v3 / Keycloak 26.1"]
    PWA -. "Passkeys / PKCE" .-> IDP
    BACK -->|"ISBN"| BOOKS["📚 BnF SRU → Open Library → Google Books"]
    BACK -->|"EAN / UPC"| MUSIC["🎵 MusicBrainz → Discogs"]
```

---

## 📁 Structure du dépôt

| Dossier | Rôle |
| --- | --- |
| [`katalog-backend/`](katalog-backend/) | API REST Java 21 (**[Yupiik Fusion 1.3](https://www.yupiik.io/fusion/)**), routes d'enrichissement **[Apache Camel](https://camel.apache.org/)**, validation OIDC JWT, persistance **[PostgreSQL](https://www.postgresql.org/)**, build OCI via **[Jib](https://github.com/GoogleContainerTools/jib)** |
| [`katalog-web/`](katalog-web/) | PWA **[React 19](https://react.dev/) + [TypeScript](https://www.typescriptlang.org/) + [Vite 6](https://vite.dev/)**, scanner caméra [html5-qrcode](https://github.com/mebjas/html5-qrcode), client OIDC PKCE |
| [`katalog-doc/`](katalog-doc/) | Documentation bilingue (EN / FR) [AsciiDoc](https://asciidoc.org/) générée avec **[Yupiik Tools Maven Plugin (`minisite`)](https://www.yupiik.io/tools-maven-plugin/)** et publiée sur [GitHub Pages](https://pages.github.com/) |
| [`demo/`](demo/) | Stack [Docker Compose](https://docs.docker.com/compose/) locale clé en main avec **[Keycloak 26.1](https://www.keycloak.org/)** (thème `fuzzyforge` + Passkeys) |
| [`deploy/pi/`](deploy/pi/) | Stack de production ARM64/AMD64 avec **[Pocket ID v3](https://pocket-id.org/)**, **[Caddy](https://caddyserver.com/)** ([Let's Encrypt](https://letsencrypt.org/) auto) ou **[Cloudflare Tunnel](https://developers.cloudflare.com/cloudflare-one/connections/connect-networks/)**, et script `update.sh` sans perte de données |

---

## 🚀 Démarrage rapide

### Stack de démo locale

Prérequis : **JDK 21**, **Maven 3.9+**, **Docker & Docker Compose**.

```bash
# 1. Construire l'image Docker du backend
mvn -f katalog-backend/pom.xml clean package jib:dockerBuild

# 2. Lancer la stack de démo (PostgreSQL + Keycloak + Backend + PWA)
docker compose -f demo/docker-compose.yml up -d --build
```

| Service | URL locale | Notes |
| --- | --- | --- |
| **PWA Katalog** | `http://localhost:3000` | Compte de démo : `loris` / `katalog` (ou inscription libre avec Passkey) |
| **Keycloak SSO** | `http://localhost:8185` | Realm `katalog` préconfiguré avec thème `fuzzyforge` |
| **API Backend** | `http://localhost:8088/api` | Protégée par JWT OIDC Bearer |

> [!TIP]
> Pour auto-héberger en production (Raspberry Pi 3 B+, serveur maison ou VPS) avec les images multi-arch `ghcr.io/fuzzyforge/katalog-{backend,web}:latest`, consultez le **[Guide d'auto-hébergement](https://katalog.fuzzyforge.org/fr/deployment-pi.html)**.

---

## 🧪 Développement & Tests

```bash
# Tests unitaires backend (routes Apache Camel + validation JWT OIDC)
mvn -f katalog-backend/pom.xml test

# Vérification TypeScript & build production de la PWA
cd katalog-web && npm ci && npm run build

# Prévisualisation locale de la documentation Yupiik Minisite (http://localhost:4200)
mvn -f katalog-doc/pom.xml yupiik-tools:serve-minisite
```

---

## 🤝 Contribuer

Les contributions sont les bienvenues ! Consultez :
- 📘 [Guide de contribution](CONTRIBUTING.md)
- 💬 [Code de conduite](CODE_OF_CONDUCT.md)
- 🛡️ [Politique de sécurité](SECURITY.md)

## 📄 Licence

Distribué sous licence **Apache License 2.0** — voir le fichier [LICENSE](LICENSE).
