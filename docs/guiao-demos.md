# Guiao das 10 demonstracoes

Sempre igual, passo a passo. Os valores "esperados" saem do codigo e dos testes: **ensaia cada demo uma vez e
corrige aqui o que vires de diferente.** Janelas abertas durante toda a defesa:

- Interface Angular, painel da rede: http://localhost:4200 (estado, plano, historico, operacoes)
- Kafka UI: http://localhost:8090 (topicos, particoes, grupos)
- Gestao dos nos: http://localhost:4200/nos/node-a, `/nos/node-b`, `/nos/node-c` (e `/nos/node-d`)
- Central: http://localhost:4200/central

Auxiliar de PowerShell (colar uma vez no terminal):

```powershell
function Post($port, $path, $json) {
  Invoke-RestMethod -Uri "http://localhost:$port$path" -Method Post -ContentType "application/json" -Body $json
}
function Balanco($port) { Invoke-RestMethod "http://localhost:$port/api/balance" }
function Plano { Invoke-RestMethod "http://localhost:8200/api/plan" }
```

## Preparacao (antes de entrar na sala)

1. `docker compose down -v` e `docker rm -f node-d` (se existir) e `docker volume rm energia_node-d-data` (se existir).
2. `docker compose up -d --build` e esperar ~1 minuto. `docker compose ps` com tudo `running`.
3. Abrir as janelas acima.

## Demo 1. Rede a correr

1. `docker compose ps`: kafka, kafka-ui, coordinator, central, node-a, node-b, node-c.
2. Kafka UI -> Topics: os 5 topicos (`energy.telemetry`, `.market`, `.allocation`, `.health` com 3 particoes; `.central` com 1). Abrir uma mensagem de `energy.telemetry`: mostrar o envelope.
3. Kafka UI -> Consumers: grupos `coordinator`, `coordinator-health`, `node-node-a`...
4. Coordinator: tres nos `AVAILABLE`. Central: http://localhost:8300/api/state.

**Dizer:** processos independentes, so falam por Kafka; o mesmo codigo corre tres vezes com `NODE_ID` e `PORT` diferentes.

## Demo 2. Novo dispositivo de consumo

```powershell
Balanco 8101
Post 8101 "/api/devices" '{"name":"Ar condicionado","type":"CONSUMPTION","powerKw":1.5,"priority":3}'
Balanco 8101
```

**Esperado:** o consumo do `node-a` sobe 1,5 kW e o balanco desce 1,5 kW; no Coordinator o `node-a` mostra o novo balanco em segundos. Sem reiniciar nada.
**Dizer:** `ENERGY_CONSUMPTION_UPDATED` com a fotografia completa; kW e potencia; numa hora simulada (10 s) sao 1,5 kWh.

## Demo 3. Novo dispositivo de producao

```powershell
Post 8101 "/api/devices" '{"name":"Painel solar","type":"PRODUCTION","productionType":"SOLAR","capacityKw":4}'
```

**Esperado:** com a hora simulada fixa as 12 h, o painel produz os 4 kW; o excedente do `node-a` (a oferta) aumenta. Mostrar tambem `POST /api/sim/hour?value=0` no no (producao solar a 0) e voltar a `12`.

## Demo 4. Nova bateria

```powershell
Post 8102 "/api/devices" '{"name":"Bateria","type":"STORAGE","capacityKwh":10,"storedKwh":6,"minReserveKwh":2,"chargeLimitKw":3,"dischargeLimitKw":2}'
(Balanco 8102).storage
```

**Esperado:** capacidade 10 kWh; a coluna Bateria do Coordinator passa a `6 / 10`. Descarga maxima 2 kW (limite de potencia); carga maxima 3 kW.
**Dizer:** a descarga so usa a energia acima da reserva minima (6 - 2 = 4 kWh utilizaveis).

## Demo 5. Remover ou desactivar um dispositivo

```powershell
$id = (Invoke-RestMethod "http://localhost:8101/api/devices" | Where-Object name -eq "Ar condicionado").id
Post 8101 "/api/devices/$id/deactivate" '{}'
Balanco 8101
```

**Esperado:** o consumo desce 1,5 kW; o `node-a` fica com o balanco anterior. `DELETE /api/devices/$id` faz o mesmo e apaga o dispositivo. A rede reavalia no ciclo seguinte (no maximo 1 s).

## Reiniciar o cenario para as demos 6 a 9

```powershell
docker compose down -v
docker rm -f node-d ; docker volume rm energia_node-d-data
docker compose up -d --build
.\scripts\novo-no.ps1 -NodeId node-d -Port 8104 -Priority 5
```

Esperar ~30 s e `.\scripts\exemplo-enunciado.ps1`.

## Demo 6. Excedentes e defices

**Esperado** no Coordinator: `node-a` +5, `node-b` -3, `node-c` +4, `node-d` -3. Excedente total 9 kW, defice total 6 kW. As operacoes `SURPLUS_DETECTED` e `DEFICIT_DETECTED` aparecem no registo; em `energy.market` ha tambem `OFFER_CREATED` e `REQUEST_CREATED`.

## Demo 7. Distribuicao entre nos

Abrir http://localhost:4200 (seccoes Plano de alocacao e Historico) ou `Plano`.

**Esperado** (todos os excedentes vao para o Coordinator; ele serve primeiro o `node-d`, critico, prioridade 5):
`SURPLUS_TO_COORDINATOR node-a -> coordinator 5 kW` e `node-c -> coordinator 4 kW` (a reserva do Coordinator fica com 9 kW), depois `COORDINATOR_SUPPLY coordinator -> node-d 3 kW` e `coordinator -> node-b 3 kW`. Sobram 3 kW na reserva do Coordinator, que carregam baterias se existirem.
O plano passa de `PROPOSED` a `CONFIRMED` quando os 4 nos confirmam; no registo: `PLAN_PROPOSED` e `PLAN_CONFIRMED`. Em `energy.allocation` ver as propostas e as confirmacoes.
**Dizer:** os nos nunca trocam energia entre si: entregam o excedente ao Coordinator, e e ele que decide quem recebe. A reserva do Coordinator so e distribuida uma vez porque ha um unico decisor (`synchronized`), e cada no confirma que tem mesmo o excedente que lhe pedem.

## Demo 8. Pedido a central

```powershell
Post 8102 "/api/devices" '{"name":"Forno industrial","type":"CONSUMPTION","powerKw":12,"priority":2}'
Start-Sleep 5 ; Plano
```

**Esperado:** o `node-b` passa a -15 kW; os excedentes (6 kW depois do `node-d`) nao chegam; sobram cerca de 9 kW que sao pedidos a central. Em `energy.central` ver `CENTRAL_REQUEST` e `CENTRAL_RESPONSE`; no plano, `CENTRAL_SUPPLY central -> node-b` (cerca de 9 kW). http://localhost:8300/api/state mostra a central a gastar producao e/ou reserva.

## Demo 9. Insuficiencia e prioridades

```powershell
Post 8102 "/api/devices" '{"name":"Piscina","type":"CONSUMPTION","powerKw":20,"priority":1}'
Start-Sleep 8 ; Plano
```

**Esperado:** o defice do `node-b` (35 kW) ultrapassa o que a central pode dar (limite de fornecimento 15 kW); o plano mostra `unmetKw` para o `node-b` e `LOAD_SHEDDING`. Na pagina http://localhost:8102 a **Piscina (prioridade 1)** passa a `SHED`; os de prioridade mais alta ficam ligados.
**Dizer:** corta-se primeiro o de menor prioridade; o consumo desejado do no nao muda, por isso o plano nao oscila. Apagar a piscina e o forno e o dispositivo volta a `ACTIVE`.

## Demo 10. No interrompido

```powershell
docker compose stop node-b
```

**Esperado:** em 6 a 7 s: operacao `NODE_UNAVAILABLE`, `node-b` `UNAVAILABLE` (sai dos totais), evento `ENERGY_NODE_UNAVAILABLE` em `energy.health`, alocacoes do no `CANCELLED` e plano novo sem ele.

```powershell
docker compose start node-b
```

**Esperado:** em poucos segundos `NODE_RECOVERED`, `AVAILABLE`, plano novo com o `node-b`. Os dispositivos continuam la (H2 em volume).
**Dizer:** 3 heartbeats seguidos em falta (2 s cada) e a regra; menos tempo daria falsos positivos, mais tempo uma reaccao lenta.

## Extra: duplicados e atrasados (se pedirem)

`.\scripts\reenviar-evento.ps1 -Port 8101`: os contadores "Duplicados descartados" e "Atrasados descartados" do Coordinator sobem.
