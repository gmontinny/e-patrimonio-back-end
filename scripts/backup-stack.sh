#!/usr/bin/env sh
# =============================================================================
# e-Patrimônio — Backup Consistente da Stack (PostgreSQL + MongoDB + Silo S3)
# =============================================================================
# Uso:
#   sh scripts/backup-stack.sh [DIRETORIO_DESTINO]
#
# Exemplo:
#   sh scripts/backup-stack.sh ./backups
#
# Pré-requisitos:
#   - Containers postgres, mongodb e silo em execução via `docker compose up -d`
#   - Arquivo .env carregado ou variáveis POSTGRES_*, MONGO_* definidas
#
# Restore (orientação):
#   1. PostgreSQL:
#        docker compose exec -T postgres pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --clean --if-exists < postgres.dump
#   2. MongoDB:
#        docker compose exec -T mongodb mongorestore --username "$MONGO_ROOT_USERNAME" --password "$MONGO_ROOT_PASSWORD" --authenticationDatabase admin --archive --gzip --drop < mongodb.archive.gz
#   3. Silo (volume silo-data):
#        docker run --rm -v gmontinny_silo-data:/data -v "$(pwd)/backups/<timestamp>:/backup" alpine sh -c "rm -rf /data/* && tar xzf /backup/silo-data.tar.gz -C /data"
# =============================================================================

set -eu

if [ -f ".env" ]; then
  set -a
  # shellcheck disable=SC1091
  . ./.env
  set +a
fi

POSTGRES_DB="${POSTGRES_DB:-patrimonio}"
POSTGRES_USER="${POSTGRES_USER:-patrimonio}"
MONGO_DATABASE="${MONGO_DATABASE:-patrimonio}"
MONGO_ROOT_USERNAME="${MONGO_ROOT_USERNAME:-admin}"
MONGO_ROOT_PASSWORD="${MONGO_ROOT_PASSWORD:?Defina MONGO_ROOT_PASSWORD no .env}"
SILO_VOLUME="${SILO_VOLUME:-gmontinny_silo-data}"

BASE_DIR="${1:-./backups}"
STAMP="$(date -u +%Y%m%d-%H%M%SZ)"
DEST_DIR="${BASE_DIR}/${STAMP}"
mkdir -p "${DEST_DIR}"

echo "[1/3] Executando pg_dump (PostgreSQL / PostGIS)..."
docker compose exec -T postgres pg_dump \
  -U "${POSTGRES_USER}" -d "${POSTGRES_DB}" -Fc \
  > "${DEST_DIR}/postgres.dump"

echo "[2/3] Executando mongodump (MongoDB / auditoria)..."
docker compose exec -T mongodb mongodump \
  --username "${MONGO_ROOT_USERNAME}" \
  --password "${MONGO_ROOT_PASSWORD}" \
  --authenticationDatabase admin \
  --db "${MONGO_DATABASE}" \
  --archive --gzip \
  > "${DEST_DIR}/mongodb.archive.gz"

echo "[3/3] Arquivando volume persistente do Silo (${SILO_VOLUME})..."
docker run --rm \
  -v "${SILO_VOLUME}:/data:ro" \
  -v "$(cd "${DEST_DIR}" && pwd):/backup" \
  alpine tar czf /backup/silo-data.tar.gz -C /data .

echo "Gerando checksums SHA-256..."
(cd "${DEST_DIR}" && sha256sum postgres.dump mongodb.archive.gz silo-data.tar.gz > SHA256SUMS)

echo "Backup concluído com sucesso em: ${DEST_DIR}"
