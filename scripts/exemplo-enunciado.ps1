# Cria os dispositivos do exemplo do enunciado (seccao 9) em 4 nos:
#   node-a  porta 8101  producao 8 kW, consumo 3 kW  -> +5
#   node-b  porta 8102  producao 2 kW, consumo 5 kW  -> -3
#   node-c  porta 8103  producao 10 kW, consumo 6 kW -> +4
#   node-d  porta 8104  producao 1 kW, consumo 4 kW  -> -3
# Usa geradores (producao constante) para o resultado nao depender da hora simulada.
# Os 4 nos tem de estar a correr antes de executar este script.

function Add-Device($port, $body) {
    $json = $body | ConvertTo-Json
    Invoke-RestMethod -Uri "http://localhost:$port/api/devices" -Method Post `
        -ContentType "application/json; charset=utf-8" `
        -Body ([System.Text.Encoding]::UTF8.GetBytes($json)) | Out-Null
}

Add-Device 8101 @{ name = "Gerador A";  type = "PRODUCTION";  productionType = "GENERATOR"; capacityKw = 8 }
Add-Device 8101 @{ name = "Consumo A";  type = "CONSUMPTION"; powerKw = 3; priority = 3 }

Add-Device 8102 @{ name = "Gerador B";  type = "PRODUCTION";  productionType = "GENERATOR"; capacityKw = 2 }
Add-Device 8102 @{ name = "Consumo B";  type = "CONSUMPTION"; powerKw = 5; priority = 3 }

Add-Device 8103 @{ name = "Gerador Escola"; type = "PRODUCTION";  productionType = "GENERATOR"; capacityKw = 10 }
Add-Device 8103 @{ name = "Consumo Escola"; type = "CONSUMPTION"; powerKw = 6; priority = 3 }

Add-Device 8104 @{ name = "Gerador Centro de saude"; type = "PRODUCTION";  productionType = "GENERATOR"; capacityKw = 1 }
Add-Device 8104 @{ name = "Consumo Centro de saude"; type = "CONSUMPTION"; powerKw = 4; priority = 5 }

Write-Host "Feito. Abre http://localhost:8200 e confirma: +5, -3, +4, -3 (excedente 9 kW, defice 6 kW)."
