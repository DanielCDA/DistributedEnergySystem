#!/bin/sh
# Acrescenta um no novo a rede em execucao, sem alterar codigo nem o docker-compose.yml.
# Uso: ./scripts/novo-no.sh node-d 8104 [prioridade]
# Para o remover: docker rm -f node-d
set -e
NODE_ID="${1:?Uso: novo-no.sh <node-id> <porta> [prioridade]}"
PORT="${2:?Uso: novo-no.sh <node-id> <porta> [prioridade]}"
PRIORITY="${3:-3}"

if ! docker image inspect energia/consumer-node:latest >/dev/null 2>&1; then
  echo "A imagem energia/consumer-node nao existe. Corre primeiro: docker compose up -d --build"
  exit 1
fi

docker run -d --name "$NODE_ID" --restart unless-stopped \
  --network energia_default \
  -e KAFKA_BOOTSTRAP=kafka:19092 \
  -e NODE_ID="$NODE_ID" -e PORT="$PORT" -e NODE_PRIORITY="$PRIORITY" \
  -p "$PORT:$PORT" \
  -v "energia_${NODE_ID}-data:/app/data" \
  energia/consumer-node:latest

echo "No $NODE_ID a arrancar em http://localhost:$PORT (aparece no Coordinator em http://localhost:8200)"
