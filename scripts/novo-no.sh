#!/bin/sh
# Acrescenta um no novo a rede em execucao, sem alterar codigo nem o docker-compose.yml.
# Uso: ./scripts/novo-no.sh node-d 8104 [prioridade]
# Para o remover: ./scripts/remover-no.sh node-d
set -e
NODE_ID="$(echo "${1:?Uso: novo-no.sh <node-id> <porta> [prioridade]}" | tr '[:upper:]' '[:lower:]')"
PORT="${2:?Uso: novo-no.sh <node-id> <porta> [prioridade]}"
PRIORITY="${3:-3}"

if ! docker image inspect energia/consumer-node:latest >/dev/null 2>&1; then
  echo "A imagem energia/consumer-node nao existe. Corre primeiro: docker compose up -d --build"
  exit 1
fi

docker run -d --name "$NODE_ID" --restart unless-stopped \
  --network energia_default \
  -e KAFKA_BOOTSTRAP=kafka:19092 \
  -e NODE_ID="$NODE_ID" -e PORT=8080 -e NODE_PRIORITY="$PRIORITY" \
  -p "$PORT:8080" \
  -v "energia_${NODE_ID}-data:/app/data" \
  energia/consumer-node:latest

# Se ja existiu um no com este nome e foi eliminado, o Coordinator volta a aceita-lo
curl -fsS -X POST "http://localhost:8200/api/nodes/$NODE_ID/readmit" >/dev/null \
  || echo "Aviso: nao foi possivel contactar o Coordinator para readmitir $NODE_ID"

echo "No $NODE_ID a arrancar em http://localhost:$PORT (API); aparece na interface em http://localhost:4200"
