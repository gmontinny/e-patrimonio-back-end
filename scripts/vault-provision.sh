#!/usr/bin/env sh
# Provisionamento de segredos no HashiCorp Vault (dev mode)
# Execute APOS `docker compose up -d vault` e ANTES de subir o servico `app`.
#
# Uso:
#   VAULT_ADDR=http://localhost:8200 \
#   VAULT_TOKEN=<seu-token> \
#   AUTH_JWT_SECRET_BASE64=$(openssl rand -base64 32) \
#   sh scripts/vault-provision.sh

set -e

VAULT_ADDR="${VAULT_ADDR:-http://localhost:8200}"
VAULT_TOKEN="${VAULT_TOKEN:?Defina VAULT_TOKEN}"
JWT_SECRET="${AUTH_JWT_SECRET_BASE64:?Defina AUTH_JWT_SECRET_BASE64}"
SILO_ACCESS="${SILO_ACCESS_KEY:-silo_admin}"
SILO_SECRET="${SILO_SECRET_KEY:-}"
GEMINI_KEY="${GEMINI_API_KEY:-}"
NEO4J_PASS="${NEO4J_PASSWORD:-}"

export VAULT_ADDR VAULT_TOKEN

echo "Provisionando segredos em $VAULT_ADDR ..."

set -- "auth.jwt.secret-base64=$JWT_SECRET"
if [ -n "$SILO_SECRET" ]; then
  set -- "$@" "storage.silo.access-key=$SILO_ACCESS" "storage.silo.secret-key=$SILO_SECRET"
fi
if [ -n "$GEMINI_KEY" ]; then
  set -- "$@" "ai.gemini.api-key=$GEMINI_KEY"
fi
if [ -n "$NEO4J_PASS" ]; then
  set -- "$@" "neo4j.password=$NEO4J_PASS"
fi

vault kv put secret/gmontinny "$@"

echo "Segredos provisionados. Execute: docker compose up -d app"
