# Acrescenta um no novo a rede em execucao, SEM alterar codigo nem o docker-compose.yml.
# Usa a mesma imagem dos nos do Compose; so mudam as variaveis de ambiente.
#
# Uso:  .\scripts\novo-no.ps1 -NodeId node-d -Port 8104 [-Priority 3]
# Para o remover:  docker rm -f node-d

param(
    [Parameter(Mandatory = $true)][string]$NodeId,
    [Parameter(Mandatory = $true)][int]$Port,
    [int]$Priority = 3
)

docker image inspect energia/consumer-node:latest *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host "A imagem energia/consumer-node nao existe. Corre primeiro: docker compose up -d --build"
    exit 1
}

docker run -d --name $NodeId --restart unless-stopped `
    --network energia_default `
    -e KAFKA_BOOTSTRAP=kafka:19092 `
    -e NODE_ID=$NodeId -e PORT=$Port -e NODE_PRIORITY=$Priority `
    -p "${Port}:${Port}" `
    -v "energia_${NodeId}-data:/app/data" `
    energia/consumer-node:latest

if ($LASTEXITCODE -eq 0) {
    Write-Host "No $NodeId a arrancar em http://localhost:$Port - aparece no Coordinator (http://localhost:8200) em poucos segundos."
}
