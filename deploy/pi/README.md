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

## 2. Builder les images ARM64 depuis ton PC (beaucoup plus rapide que sur le Pi)

Depuis ton PC Linux, dans `~/projets/fuzzyforge/biblioris` :

```bash
# 1. Backend ARM64 (via Jib)
mvn -f biblioris-backend/pom.xml clean package jib:buildTar -Dimage.arch=arm64 -DskipTests

# 2. Frontend PWA ARM64 (via Docker buildx)
docker buildx build --platform linux/arm64 -t fuzzyforge/biblioris-web:0.1.0-SNAPSHOT --output type=docker,dest=/tmp/biblioris-web-arm64.tar biblioris-web

# 3. Transférer et charger sur le Pi (remplacer pi@<IP_DU_PI>)
scp biblioris-backend/target/jib-image.tar /tmp/biblioris-web-arm64.tar pi@<IP_DU_PI>:/tmp/
ssh pi@<IP_DU_PI> "docker load -i /tmp/jib-image.tar && docker load -i /tmp/biblioris-web-arm64.tar && rm -f /tmp/jib-image.tar /tmp/biblioris-web-arm64.tar"
rm -f /tmp/biblioris-web-arm64.tar
```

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
