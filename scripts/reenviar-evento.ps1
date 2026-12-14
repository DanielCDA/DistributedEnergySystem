# Prova o tratamento de duplicados e de eventos atrasados com a rede a correr.
# Pede ao no (porta indicada) que reenvie o seu ultimo evento igual (duplicado) e que publique
# um evento com sequence antiga (atrasado). Depois mostra os contadores do Coordinator.
#
# Uso:  .\scripts\reenviar-evento.ps1 [-Port 8101]

param([int]$Port = 8101)

function Metrics { (Invoke-RestMethod "http://localhost:8200/api/state").metrics }

$before = Metrics
Write-Host "Antes:  duplicados=$($before.duplicatesDiscarded)  atrasados=$($before.staleDiscarded)"

Invoke-RestMethod -Uri "http://localhost:$Port/api/debug/duplicate" -Method Post | Out-Null
Invoke-RestMethod -Uri "http://localhost:$Port/api/debug/stale" -Method Post | Out-Null
Start-Sleep -Seconds 2

$after = Metrics
Write-Host "Depois: duplicados=$($after.duplicatesDiscarded)  atrasados=$($after.staleDiscarded)"
if ($after.duplicatesDiscarded -gt $before.duplicatesDiscarded -and $after.staleDiscarded -gt $before.staleDiscarded) {
    Write-Host "OK: o duplicado foi ignorado e o atrasado foi descartado (ver tambem a tabela de operacoes em http://localhost:8200)."
} else {
    Write-Host "ATENCAO: os contadores nao subiram. O no $Port esta a correr e ja publicou algum evento?"
}
