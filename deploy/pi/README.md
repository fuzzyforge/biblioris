# Déploiement Biblioris + Pocket ID sur Raspberry Pi 3 B+ (ARM64)

Stack allégée (~450–500 Mo de RAM au total) conçue pour tourner confortablement sur un **Raspberry Pi 3 B+ (1 Go RAM)** sous **Raspberry Pi OS Lite 64-bit**, avec **Pocket ID v3** (SSO OIDC + Passkeys/biométrie natives, ~40 Mo de RAM) à la place de Keycloak.

> Le backend et la PWA parlant en OIDC standard, tu pourras rebasculer vers Keycloak plus tard simplement en changeant `biblioris.oidcIssuer`, `biblioris.oidcJwksUri` et `biblioris.oidcClientId`.

---

## 1. Préparer le Raspberry Pi 3 B+

1. Flasher **Raspberry Pi OS Lite (64-bit)** (ARM64 obligatoire pour `postgres`, `pocket-id`, `eclipse-temurin`, `caddy`).
2. Installer Docker + Docker Compose :
   ```bash
   curl -fsSL https://get.docker.com | sh
   sudo usermod -aG docker "$USER"
   # Se déconnecter / reconnecter
   ```
3. Ajouter 1 Go de swap de sécurité (recommandé sur 1 Go de RAM, même si la stack reste sous 550 Mo) :
   ```bash
   sudo fallocate -l 1G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
   echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
   ```
4. Cloner le dépôt sur le Pi :
   ```bash
   git clone https://github.com/fuzzyforge/biblioris.git
   cd biblioris/deploy/pi
   ```

---

## 2. Images Docker multi-arch (`ghcr.io`)

À chaque `git push` sur `master`, GitHub Actions (`.github/workflows/docker.yml`) build et publie automatiquement les images `linux/amd64` + `linux/arm64` :
- `ghcr.io/fuzzyforge/biblioris-backend:latest`
- `ghcr.io/fuzzyforge/biblioris-web:latest`

> **Première publication uniquement** : passe la visibilité des deux packages en **Public** dans GitHub (*Organization `fuzzyforge` → Packages → Package settings → Change visibility*), pour que le Pi puisse faire `docker compose pull` sans `docker login`.

Pour mettre à jour Biblioris sur le Pi par la suite :
```bash
cd ~/projets/biblioris/deploy/pi
docker compose --profile caddy pull && docker compose --profile caddy up -d
```

*(Option secours sans passer par GHCR : `./deploy/pi/deploy.sh` build en local et envoie en SSH.)*

---

## 3. Configurer le HTTPS (2 options)

### Option A — 0 € avec DuckDNS + Caddy
1. Créer 2 sous-domaines gratuits sur [duckdns.org](https://www.duckdns.org) pointant vers l'IP publique de ta box :
   - ex. `biblioris-fuzzyforge.duckdns.org`
   - ex. `sso-fuzzyforge.duckdns.org`
2. Sur ta box internet, rediriger les ports **TCP 80** et **TCP 443** vers l'IP locale du Pi.
3. Lancer la stack avec `--profile caddy`.

### Option B — Cloudflare Tunnel (zéro port à ouvrir sur la box)
1. Si tu as un domaine chez Cloudflare, créer un tunnel dans *Zero Trust → Networks → Tunnels*.
2. Ajouter 2 *Public Hostnames* dans le tunnel :
   - `biblioris.<ton-domaine>` → `http://web:80`
   - `sso.<ton-domaine>` → `http://pocket-id:1411`
3. Copier le `TUNNEL_TOKEN` dans `.env` et lancer avec `--profile cloudflare`.

---

## 4. Configurer `.env` et démarrer

Sur le Pi, dans `biblioris/deploy/pi` :

```bash
cp .env.example .env
openssl rand -base64 32   # Copier le résultat dans POCKET_ID_ENCRYPTION_KEY
nano .env
```

Démarrer la stack (avec Caddy) :
```bash
docker compose --profile caddy up -d
```

---

## 5. Initialiser Pocket ID (2 minutes)

1. Ouvrir `https://<POCKET_ID_DOMAIN>/setup` depuis ton téléphone ou ton PC et créer ton compte admin avec ta **Passkey (biométrie)**.
2. Dans Pocket ID → **OIDC Clients → Add OIDC Client** :
   - **Name** : `Biblioris`
   - **Callback URLs** : `https://<BIBLIORIS_DOMAIN>/`
   - **Logout Callback URLs** : `https://<BIBLIORIS_DOMAIN>/`
   - **Public Client** : **activé** (PKCE S256 sans client secret)
3. Copier le **Client ID** généré par Pocket ID dans `.env` (`OIDC_CLIENT_ID=...`), puis redémarrer le backend :
   ```bash
   docker compose --profile caddy up -d backend
   ```
4. Ouvrir `https://<BIBLIORIS_DOMAIN>` → connexion biométrique via Pocket ID !

---

## Sauvegarde rapide (recommandé sur carte SD)

```bash
docker exec biblioris-postgres pg_dump -U biblioris biblioris > backup-$(date +%F).sql
```
