#!/bin/sh
# Elimina um no da rede: pede ao Coordinator para o eliminar (deixa de aparecer, mesmo que volte a correr)
# e apaga o contentor. Com --apagar-dados apaga tambem o volume com os dispositivos do no.
# Uso: ./scripts/remover-no.sh node-d [--apagar-dados]
NODE_ID="$(echo "${1:?Uso: remover-no.sh <node-id> [--apagar-dados]}" | tr '[:upper:]' '[:lower:]')"

if curl -fsS -X DELETE "http://localhost:8200/api/nodes/$NODE_ID" >/dev/null; then
  echo "No $NODE_ID eliminado no Coordinator."
else
  echo "Aviso: nao foi possivel contactar o Coordinator. O no pode voltar a aparecer."
fi

docker rm -f "$NODE_ID" >/dev/null 2>&1
echo "Contentor $NODE_ID apagado (se existia)."

if [ "$2" = "--apagar-dados" ]; then
  docker volume rm "energia_${NODE_ID}-data" >/dev/null 2>&1
  echo "Volume energia_${NODE_ID}-data apagado (se existia)."
fi
