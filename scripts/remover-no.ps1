# Elimina um no da rede: pede ao Coordinator para o eliminar (deixa de aparecer, mesmo que volte a correr)
# e apaga o contentor. Com -ApagarDados apaga tambem o volume com os dispositivos do no.
#
# Uso:  .\scripts\remover-no.ps1 -NodeId node-d [-ApagarDados]
# Para o voltar a criar com o mesmo nome: .\scripts\novo-no.ps1 -NodeId node-d -Port 8104 (readmite-o sozinho)

param(
    [Parameter(Mandatory = $true)][string]$NodeId,
    [switch]$ApagarDados
)

$NodeId = $NodeId.ToLower()

try {
    Invoke-RestMethod -Method Delete -Uri "http://localhost:8200/api/nodes/$NodeId" | Out-Null
    Write-Host "No $NodeId eliminado no Coordinator."
} catch {
    Write-Host "Aviso: nao foi possivel contactar o Coordinator (esta a correr?). O no pode voltar a aparecer."
}

docker rm -f $NodeId *> $null
Write-Host "Contentor $NodeId apagado (se existia)."

if ($ApagarDados) {
    docker volume rm "energia_${NodeId}-data" *> $null
    Write-Host "Volume energia_${NodeId}-data apagado (se existia)."
}
