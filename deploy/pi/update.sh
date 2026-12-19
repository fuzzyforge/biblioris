#!/usr/bin/env bash
set -euo pipefail

# Mise a jour securisee de Katalog sur le serveur / Raspberry Pi (zero perte de donnees).
# - Sauvegarde PostgreSQL (.sql.gz) + Pocket ID avant tout changement (rotation : 14 derniers)
# - Met a jour le depot Git et telecharge les nouvelles images GHCR avant de redemarrer
# - Redemarre proprement sans jamais supprimer les volumes
# - Verifie la sante des conteneurs et nettoie les anciennes images Docker
#
# Usage (sur le Pi) :
#   ./deploy/pi/update.sh            # profil caddy par defaut
#   COMPOSE_PROFILE=cloudflare ./deploy/pi/update.sh

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
COMPOSE_PROFILE="${COMPOSE_PROFILE:-caddy}"
BACKUP_DIR="${BACKUP_DIR:-$HOME/backups/katalog}"
KEEP_BACKUPS="${KEEP_BACKUPS:-14}"
STAMP="$(date +%F_%H-%M-%S)"

cd "$SCRIPT_DIR"

if [ ! -f .env ]; then
  echo "ERREUR : fichier $SCRIPT_DIR/.env introuvable." >&2
  exit 1
fi

set -a
# shellcheck disable=SC1091
source .env
set +a

PG_USER="${POSTGRES_USER:-katalog}"
PG_DB="${POSTGRES_DB:-katalog}"

mkdir -p "$BACKUP_DIR"

echo "==> [1/5] Sauvegarde avant mise a jour ($BACKUP_DIR)..."
if docker ps --format '{{.Names}}' | grep -qx 'katalog-postgres'; then
  PG_DUMP_FILE="$BACKUP_DIR/postgres-${STAMP}.sql.gz"
  docker exec katalog-postgres pg_dump -U "$PG_USER" "$PG_DB" | gzip > "$PG_DUMP_FILE"
  if [ ! -s "$PG_DUMP_FILE" ]; then
    echo "ERREUR : le dump PostgreSQL est vide ($PG_DUMP_FILE). Mise a jour annulee." >&2
    exit 1
  fi
  echo "    PostgreSQL sauvegarde : $PG_DUMP_FILE ($(du -h "$PG_DUMP_FILE" | cut -f1))"
else
  echo "    katalog-postgres non demarre — sauvegarde Postgres ignoree."
fi

if docker ps --format '{{.Names}}' | grep -qx 'katalog-pocket-id'; then
  PID_BACKUP_FILE="$BACKUP_DIR/pocket-id-${STAMP}.tar.gz"
  docker cp katalog-pocket-id:/app/data - | gzip > "$PID_BACKUP_FILE"
  echo "    Pocket ID sauvegarde  : $PID_BACKUP_FILE ($(du -h "$PID_BACKUP_FILE" | cut -f1))"
fi

# Rotation : conserver les N sauvegardes les plus recentes par type
for prefix in postgres pocket-id; do
  (ls -1t "$BACKUP_DIR"/${prefix}-* 2>/dev/null || true) | tail -n +$((KEEP_BACKUPS + 1)) | xargs -r rm -f
done

echo "==> [2/5] Mise a jour du depot Git..."
git -C "$REPO_ROOT" pull --ff-only

echo "==> [3/5] Telechargement des nouvelles images GHCR..."
docker compose --profile "$COMPOSE_PROFILE" pull

echo "==> [4/5] Redemarrage de la stack (volumes conserves)..."
docker compose --profile "$COMPOSE_PROFILE" up -d --remove-orphans

echo "==> [5/5] Verification & nettoyage des anciennes images..."
docker image prune -f >/dev/null
docker compose --profile "$COMPOSE_PROFILE" ps
echo ""
echo "Espace disque restant : $(df -h / | awk 'NR==2 {print $4 " libre / " $2 " (" $5 " utilise)"}')"
echo "==> Mise a jour terminee avec succes !"
