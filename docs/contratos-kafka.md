# Contratos Kafka

Tudo o que os componentes trocam entre si passa pelo Kafka (excepto a API REST de gestao de cada no e os paineis).
Os nomes dos topicos estao em `common/.../Topics.java` e os tipos de evento em `common/.../EventTypes.java`.

## 1. Envelope (igual em todos os eventos)

| Campo | Tipo | Para que serve |
|---|---|---|
| `eventId` | UUID | Identificador unico. Serve para detectar **duplicados** |
| `eventType` | texto | Tipo do evento (tabela da seccao 3) |
| `nodeId` | texto | Quem emitiu (`node-a`, `coordinator`, `central`...) |
| `sequence` | inteiro | So sobe, por emissor. Serve para detectar **atrasados e fora de ordem**. E o relogio em milissegundos (`max(anterior+1, agora)`), por isso continua a crescer depois de um reinicio |
| `occurredAt` | ISO-8601 | Momento em que ocorreu |
| `correlationId` | texto ou nulo | Liga um pedido a sua resposta (numero do plano; `requestId` da central) |
| `payload` | objecto | Os dados do evento |

Serializacao: JSON (Jackson 3, classe `Json`). Chaves e valores sao `String` no Kafka.

## 2. Topicos, chaves e particoes

| Topico | Chave | Particoes | Quem publica | Quem consome (grupo) |
|---|---|---|---|---|
| `energy.telemetry` | `nodeId` | 3 | Consumer Nodes | Coordinator (`coordinator`, 3 consumidores concorrentes) |
| `energy.market` | `nodeId` | 3 | Coordinator | Ninguem processa; serve de registo observavel (Kafka UI) |
| `energy.allocation` | `nodeId` | 3 | Coordinator (propostas) e nos (confirmacoes) | Nos (`node-<id>`, um grupo por no) e Coordinator (`coordinator-allocation`) |
| `energy.health` | `nodeId` | 3 | Nos (heartbeat) e Coordinator (NODE_UNAVAILABLE e NODE_RECOVERED) | Coordinator (`coordinator-health`) |
| `energy.central` | `requestId` | 1 | Coordinator (pedidos) e central (respostas) | Central (`central`) e Coordinator (`coordinator-central`) |

**Porque estas chaves.** Com a chave `nodeId`, todos os eventos de um no vao para a mesma particao e chegam por ordem ao
mesmo consumidor: a ordem por no e garantida pelo Kafka. Entre nos nao ha ordem e o desenho nao depende dela.
O `energy.central` tem 1 particao para manter a ordem dos pedidos (a central serve-os pela ordem de chegada e o
Coordinator envia-os ja por prioridade de no).

Desvio face ao enunciado/plano, a documentar: em `energy.allocation` a chave e o `nodeId` (cada no ve as suas
propostas por ordem) e nao o `allocationId`; a confirmacao e **por plano** (`planVersion`) e nao por alocacao.

## 3. Eventos e payloads

### energy.telemetry (nos -> Coordinator)

O payload e sempre a **fotografia completa** do no (`NodeSnapshot`), nunca so a diferenca. Perder um evento
intermedio nao estraga nada: o seguinte tem o estado todo.

| `eventType` | Quando |
|---|---|
| `ENERGY_PRODUCTION_UPDATED` | Altera-se um dispositivo de producao |
| `ENERGY_CONSUMPTION_UPDATED` | Altera-se um dispositivo de consumo, ou o corte por prioridade muda |
| `ENERGY_STORAGE_UPDATED` | Altera-se um dispositivo de armazenamento |
| `ENERGY_NODE_STATE` (extra) | De 5 em 5 segundos e quando se muda a hora simulada |

`NodeSnapshot`: `nodeId`, `nodePriority`, `simHour`, `productionKw`, `consumptionKw` (consumo **desejado**, inclui
dispositivos cortados), `shedKw`, `netKw` (= producao - consumo desejado), `storage` e `devices`.
`storage`: `storedKwh`, `capacityKwh`, `minReserveKwh`, `maxChargeKw`, `maxDischargeKw` (limites reais neste tick).
`devices[]`: `id`, `name`, `type`, `state`, `effectiveKw`, `priority`.

### energy.market (Coordinator, informativo)

| `eventType` | Payload | Quando |
|---|---|---|
| `ENERGY_SURPLUS_DETECTED` | `nodeId`, `surplusKw`, `surplusKwh` | O no passa a ter excedente, ou muda 0,1 kW ou mais |
| `ENERGY_OFFER_CREATED` | `nodeId`, `offerKw`, `offerKwh` | Junto com o anterior: o excedente e uma oferta |
| `ENERGY_DEFICIT_DETECTED` | `nodeId`, `deficitKw`, `deficitKwh` | O no passa a ter defice, ou muda 0,1 kW ou mais |
| `ENERGY_REQUEST_CREATED` | `nodeId`, `requestKw`, `requestKwh` | Junto com o anterior: o defice e um pedido |

`kWh = kW x 1 hora simulada` (`Sim.TICK_HOURS = 1`).

### energy.allocation

| `eventType` | Emissor | Payload |
|---|---|---|
| `ENERGY_ALLOCATION_PROPOSED` | Coordinator | `planVersion`, `nodeId` (destinatario), `items[]` com `allocationId`, `type`, `fromNodeId`, `toNodeId`, `powerKw` |
| `ENERGY_ALLOCATION_CONFIRMED` | No | `planVersion`, `nodeId`, `accepted` (true ou false), `reason`; `correlationId` = `planVersion` |

Tipos de alocacao: `SURPLUS_TO_COORDINATOR` (o no entrega o excedente ao Coordinator: `from` = no, `to` = `coordinator`), `COORDINATOR_SUPPLY` (o Coordinator entrega energia a um no com defice: `from` = `coordinator`), `BATTERY_DISCHARGE`, `BATTERY_CHARGE` (o Coordinator manda carregar com a sobra da sua reserva: `from` = `coordinator`), `CENTRAL_SUPPLY`, `LOAD_SHEDDING`. `TRANSFER` (no para no) ficou so para ler historico antigo e ja nao e gerado.
Uma recusa (`accepted=false`) e uma extensao ao enunciado: o no recusa se a bateria nao consegue o que lhe pedem.

### energy.health

| `eventType` | Emissor | Payload |
|---|---|---|
| `ENERGY_NODE_HEARTBEAT` | No, de 2 em 2 s | `status: "UP"` |
| `ENERGY_NODE_UNAVAILABLE` | Coordinator | `nodeId`, `silentMs`, `timeoutMs` |
| `ENERGY_NODE_RECOVERED` | Coordinator | `nodeId` |
| `ENERGY_NODE_REMOVED` | Coordinator, quando um no e eliminado (`DELETE /api/nodes/{nodeId}`) | `nodeId` |

### energy.central

| `eventType` | Emissor | Payload |
|---|---|---|
| `ENERGY_CENTRAL_REQUEST` | Coordinator | `requestId`, `nodeId`, `requestedKwh` |
| `ENERGY_CENTRAL_RESPONSE` | Central | `requestId`, `nodeId`, `requestedKwh`, `grantedKwh`, `unmetKwh`, `fromProductionKwh`, `fromStorageKwh` |

Tipos **extra** ao enunciado (documentados aqui como pede o enunciado): `ENERGY_NODE_STATE`, `ENERGY_NODE_HEARTBEAT`,
`ENERGY_NODE_RECOVERED`, `ENERGY_NODE_REMOVED`, `ENERGY_CENTRAL_REQUEST`, `ENERGY_CENTRAL_RESPONSE`, e a recusa de plano.

**No eliminado.** Diferente de `UNAVAILABLE` (que recupera sozinho quando o no volta), um no eliminado fica guardado
na tabela `REMOVED_NODE` do Coordinator. Toda a telemetria e os heartbeats com esse `nodeId` sao ignorados
(metrica `removedIgnored`), tambem depois de um reinicio do Coordinator. So volta com `POST /api/nodes/{nodeId}/readmit`,
que o script `novo-no` chama sozinho.

## 4. Regras de processamento

| Situacao | Regra | Onde esta no codigo |
|---|---|---|
| Duplicado (mesmo `eventId`) | Ignorado e contado. O Coordinator guarda os `eventId` ja processados na base de dados (1 hora) | `DeduplicationService`, `TelemetryProcessor` |
| Atrasado ou fora de ordem | Se a `sequence` for menor ou igual a ultima vista desse no, o evento e descartado e registado (`STALE_DISCARDED`) | `GlobalState.apply` |
| Ordem | Garantida por no (chave `nodeId`); entre nos nao ha ordem | Chave de particao |
| Entrega | **At-least-once**: o offset so avanca depois de o listener terminar. O `eventId` so e marcado como processado no fim | `TelemetryListener`, `DeduplicationService` |
| Efeito de exactamente uma vez | Duplicados ignorados por `eventId` e repeticoes ignoradas por `sequence` | acima |
| Produtor | `acks=all` e `enable.idempotence=true` (o Kafka evita duplicados causados por reenvios do produtor) | `application.yaml` de cada componente |
| Planos | `planVersion` baseada no relogio. O no ignora propostas com versao menor, e confirma de novo se a versao for igual. O Coordinator ignora confirmacoes de planos ja substituidos | `NodeControl`, `AllocationService.onConfirmation` |
| Pedidos a central | O `requestId` inclui no, tick e valor: o mesmo pedido da sempre a mesma resposta (idempotente). A central ignora pedidos com mais de 15 s | `CentralState`, `CentralListener` |
| Alocacoes | Estados `PROPOSED`, `CONFIRMED`, `REJECTED`, `SUPERSEDED`, `CANCELLED` (por tempo esgotado, recusa ou queda de um no) | `AllocationStatus` |
| Falha de um no | 6 s sem sinais: `NODE_UNAVAILABLE`, alocacoes canceladas, plano novo sem ele | `FailureDetector` |
