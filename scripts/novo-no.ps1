# Acrescenta um no novo a rede em execucao, SEM alterar codigo nem o docker-compose.yml.
# Usa a mesma imagem dos nos do Compose; so mudam as variaveis de ambiente.
# O contentor tem o nome do no (o nginx da interface Angular chega-lhe por <NodeId>:8080);
# -Port e so a porta no computador. O no aparece sozinho no menu da interface em http://localhost:4200.
#
# Uso:  .\scripts\novo-no.ps1 -NodeId node-d -Port 8104 [-Priority 3]
# Para o remover:  .\scripts\remover-no.ps1 -NodeId node-d

param(
    [Parameter(Mandatory = $true)][string]$NodeId,
    [Parameter(Mandatory = $true)][int]$Port,
    [int]$Priority = 3
)

# O DNS do Docker nao distingue maiusculas: node-D e node-d seriam o mesmo destino para o nginx
$NodeId = $NodeId.ToLower()

docker image inspect energia/consumer-node:latest *> $null
if ($LASTEXITCODE -ne 0) {
    Write-Host "A imagem energia/consumer-node nao existe. Corre primeiro: docker compose up -d --build"
    exit 1
}

docker run -d --name $NodeId --restart unless-stopped `
    --network energia_default `
    -e KAFKA_BOOTSTRAP=kafka:19092 `
    -e NODE_ID=$NodeId -e PORT=8080 -e NODE_PRIORITY=$Priority `
    -p "${Port}:8080" `
    -v "energia_${NodeId}-data:/app/data" `
    energia/consumer-node:latest

if ($LASTEXITCODE -eq 0) {
    # Se ja existiu um no com este nome e foi eliminado, o Coordinator volta a aceita-lo
    try {
        Invoke-RestMethod -Method Post -Uri "http://localhost:8200/api/nodes/$NodeId/readmit" | Out-Null
    } catch {
        Write-Host "Aviso: nao foi possivel contactar o Coordinator para readmitir $NodeId (esta a correr?)."
    }
    Write-Host "No $NodeId a arrancar em http://localhost:$Port (API) - aparece na interface (http://localhost:4200) em poucos segundos."
}
