#!/usr/bin/env bash
set -euo pipefail

# Deploiement / mise a jour de Biblioris sur Raspberry Pi (ARM64) depuis le PC de dev.
# Usage :
#   ./deploy/pi/deploy.sh            # backend + web + compose up
#   ./deploy/pi/deploy.sh backend    # backend uniquement
#   ./deploy/pi/deploy.sh web        # web uniquement
#
# Variables optionnelles :
#   PI_HOST=lobtx@192.168.1.11
#   PI_DIR=~/projets/biblioris
#   COMPOSE_PROFILE=caddy            # ou cloudflare

TARGET="${1:-all}"
PI_HOST="${PI_HOST:-lobtx@192.168.1.11}"
PI_DIR="${PI_DIR:-~/projets/biblioris}"
COMPOSE_PROFILE="${COMPOSE_PROFILE:-caddy}"

REPO_ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

build_and_push_backend() {
  echo "==> [backend] Build Maven + Jib ARM64..."
  mvn -f "$REPO_ROOT/biblioris-backend/pom.xml" clean package jib:buildTar \
    -Dimage.arch=arm64 \
    -Dimage.name=ghcr.io/fuzzyforge/biblioris-backend:latest \
    -DskipTests -q
  echo "==> [backend] Envoi et chargement sur $PI_HOST..."
  ssh "$PI_HOST" "docker load" < "$REPO_ROOT/biblioris-backend/target/jib-image.tar"
  rm -f "$REPO_ROOT/biblioris-backend/target/jib-image.tar"
}

build_and_push_web() {
  echo "==> [web] Build Vite PWA..."
  (cd "$REPO_ROOT/biblioris-web" && npm run build)

  echo "==> [web] Build image Nginx ARM64..."
  mkdir -p "$TMP_DIR/web-ctx"
  cp -r "$REPO_ROOT/biblioris-web/dist" "$REPO_ROOT/biblioris-web/nginx.conf" "$TMP_DIR/web-ctx/"
  cat > "$TMP_DIR/web-ctx/Dockerfile" <<'EOF'
FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY dist /usr/share/nginx/html
EXPOSE 80
EOF
  docker buildx build --platform linux/arm64 \
    -t ghcr.io/fuzzyforge/biblioris-web:latest \
    --output "type=docker,dest=$TMP_DIR/biblioris-web-arm64.tar" \
    "$TMP_DIR/web-ctx"

  echo "==> [web] Envoi et chargement sur $PI_HOST..."
  ssh "$PI_HOST" "docker load" < "$TMP_DIR/biblioris-web-arm64.tar"
}

case "$TARGET" in
  all)
    build_and_push_backend
    build_and_push_web
    ;;
  backend)
    build_and_push_backend
    ;;
  web)
    build_and_push_web
    ;;
  *)
    echo "Usage: $0 [all|backend|web]" >&2
    exit 1
    ;;
esac

echo "==> Redemarrage de la stack sur $PI_HOST..."
ssh "$PI_HOST" "cd $PI_DIR && git pull --ff-only && cd deploy/pi && docker compose --profile $COMPOSE_PROFILE up -d && docker image prune -f"

echo "==> Deploiement termine !"
