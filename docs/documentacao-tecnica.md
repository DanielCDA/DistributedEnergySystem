# Documentacao tecnica: decisoes e justificacoes

## 1. Visao geral

Quatro tipos de processo, independentes, que so comunicam por Kafka:

- **Consumer Node** (varias instancias do mesmo codigo): dispositivos, balanco, API REST, base H2 propria.
- **Interface Angular** (`frontend`): aplicacao de pagina unica que mostra a rede, a central e gere os dispositivos de cada no.
- **Coordinator** (uma instancia): estado global, deteccao de excedentes e deficits, alocacao, deteccao de falhas, registo de operacoes.
- **Production and Reserve Central**: producao simulada e reserva; responde a pedidos de energia.
- **Kafka** (KRaft, 1 broker) e o Kafka UI para monitorizar.

Diagramas em [diagramas.md](diagramas.md); contratos em [contratos-kafka.md](contratos-kafka.md).

## 2. Decisoes e porque

| Decisao | Porque | Alternativa que se rejeitou |
|---|---|---|
| Java 21, Spring Boot 4, Spring Kafka, Maven | Stack que o grupo domina; Spring Kafka da consumidores concorrentes e gestao de offsets pronta | Kafka Streams: mais poderoso, mas mais dificil de explicar e alterar na defesa |
| Kafka em modo KRaft, 1 broker | Sem Zookeeper, menos pecas. Um broker chega para a demonstracao | 3 brokers: replicacao real, mas mais pesado e sem ganho para o enunciado |
| Telemetria como **fotografia completa** | Perder ou reordenar um evento nao estraga o estado: o seguinte tem tudo. Simplifica a deteccao de atrasados | Eventos de diferenca (deltas): menores, mas um evento perdido corrompe o estado |
| Chave de particao = `nodeId` | Ordem por no garantida pelo Kafka; todos os eventos de um no vao para o mesmo consumidor | Sem chave: dispersa os eventos e perde a ordem |
| 3 particoes e 3 consumidores concorrentes no Coordinator | Processamento em paralelo; o numero de nos pode crescer sem mudar o desenho | 1 particao: sem paralelismo |
| `sequence` = relogio em milissegundos | Continua a crescer depois de um reinicio do no, por isso nunca confunde um evento novo com um atrasado | Contador em memoria: volta a 0 no reinicio e tudo seria descartado como atrasado |
| Deduplicacao por `eventId` guardada em H2 | Sobrevive ao reinicio do Coordinator; so e marcada **depois** de processar | Conjunto em memoria: perde-se no reinicio |
| At-least-once e idempotencia | Nunca se perde um evento; as repeticoes sao inofensivas por `eventId` e por `sequence` | Exactly-once com transacoes Kafka: mais complexo do que o necessario |
| Tempo simulado: 1 hora = 10 s reais | Cada processo calcula a hora a partir do relogio real e do mesmo factor, sem trocar mensagens. kWh = kW x 1 hora simulada | Servico de relogio central: mais um ponto de falha |
| Heartbeat de 2 s e limite de 6 s | Tres heartbeats seguidos em falta ja e muito improvavel de ser acaso; mais tempo tornaria a reaccao lenta | 2 s: falsos positivos por um atraso pontual |
| Uma unica decisao de alocacao, synchronized | Elimina a corrida: dois planos nunca usam o mesmo excedente porque so ha um decisor de cada vez | Varios Coordinators: exigiria consenso entre eles |
| Regra de alocacao isolada em `AllocationPolicy` | Mudar a regra na defesa e mudar uma classe | Regras espalhadas pelo `AllocationService` |
| Plano so e publicado se mudar (impressao digital) | Evita inundar a rede com planos iguais de segundo a segundo | Publicar sempre |
| Interface em **Angular** (componentes standalone, signals, `HttpClient`, RxJS) |  Requisito do projecto. Uma so aplicacao serve o painel do Coordinator, a central e a gestao de qualquer no; as paginas HTML simples que cada componente servia foram substituidas | Uma pagina HTML por componente: repetia codigo e nao mostrava a rede toda num sitio |
| O browser so fala com um servidor, que faz **proxy** (nginx; `proxy.conf.js` no `ng serve`) | Sem CORS e sem alterar os backends; os nos sao encontrados pelo nome do contentor (`/nodes/<nodeId>/` vai para `<nodeId>:8080`), por isso um no novo funciona sem tocar na interface | Activar CORS em todos os componentes e guardar as portas de cada no na interface |
| Atualizacao por **polling** de 2 em 2 s | Simples e robusta; o estado muda a ritmo de segundos | WebSocket ou SSE: tempo real, mas mais pecas para o mesmo ganho |
| H2 em ficheiro, uma base por componente, em volume | Os dispositivos sobrevivem a um reinicio; sem servidor de base de dados | PostgreSQL: mais uma peca para nada |

## 3. Como funciona cada parte

### Consumer Node
- `Device` (uma tabela, tres tipos) guarda consumo, producao e armazenamento com todos os atributos do enunciado.
- `BalanceService.snapshot()` calcula o balanco: consumo so se ligado e dentro da janela horaria (e vezes o ciclo de utilizacao); producao solar segue o sol; baterias somam capacidades. Os limites da bateria vem em kW: `min(limite de potencia, energia disponivel / 1 hora)`. E assim que se distingue **kW** (potencia num instante) de **kWh** (energia = potencia x tempo).
- `NodePublisher` publica a fotografia a cada alteracao e de 5 em 5 s, e o heartbeat de 2 em 2 s.
- `NodeControl` recebe as propostas, valida-as contra o estado actual (limites da bateria, consumo cortavel) e responde com uma confirmacao ou uma recusa. `BatteryController` faz a bateria seguir o ponto de operacao e `LoadShedder` corta os dispositivos de menor prioridade.

### Coordinator
- `TelemetryListener` (3 consumidores) -> `TelemetryProcessor`: duplicado? atrasado? actualiza `GlobalState`; detecta excedente ou defice e publica `SURPLUS/OFFER` ou `DEFICIT/REQUEST`.
- `AllocationService.evaluate()` corre de segundo a segundo: constroi as entradas dos nos disponiveis, corre a politica, pede a central o que falta, e se o plano mudou publica uma proposta por no.
- `DefaultAllocationPolicy` (funcao pura): **toda a energia partilhada passa pelo Coordinator**. (1) Cada no com excedente entrega-o ao Coordinator (`SURPLUS_TO_COORDINATOR`), que forma a sua reserva; (2) o Coordinator decide quem recebe: nos com defice, por prioridade do no (`COORDINATOR_SUPPLY`); (3) bateria propria acima da reserva e dentro do limite; (4) central dentro do que ela aceitou dar; (5) o resto e energia nao satisfeita e vira `LOAD_SHEDDING`. O que sobra na reserva do Coordinator carrega baterias de qualquer no, por prioridade (`BATTERY_CHARGE` de `coordinator` para o no). Cada no valida que tem mesmo o excedente que o Coordinator lhe pede.
- Duas fases: `ALLOCATION_PROPOSED` e `ALLOCATION_CONFIRMED`. Sem confirmacao de todos em 6 s, o plano e cancelado (`TIMEOUT`) e proposto de novo ao fim de 3 s. Uma recusa faz o mesmo.
- `FailureDetector`: 6 s sem sinais -> `NODE_UNAVAILABLE`, cancela as alocacoes do no, reavalia sem ele. O no volta quando enviar telemetria nova.

### Central
- Producao simulada (capacidade x factor de carga), armazenamento com reserva minima e limite de fornecimento por tick. `CentralState.supply` serve primeiro da producao e depois do armazenamento; o que nao der fica como nao satisfeito. Pedidos idempotentes por `requestId`.

## 4. Limitacoes conhecidas (sabe-las dizer na defesa)

- **O Coordinator e um ponto unico.** Se cair, os nos continuam a funcionar com o ultimo plano; o Kafka guarda os eventos; ao voltar retoma do offset e o estado global recompoe-se em ate 5 s com a telemetria periodica. Nao ha Coordinator de reserva.
- **O no aplica a proposta ao receber-la e so depois confirma.** Se o Coordinator cancelar por tempo esgotado, o no fica com um plano que o Coordinator ja deu como cancelado, ate ao plano seguinte (3 s depois). A alternativa, em que o no so aplica depois de uma ordem de commit do Coordinator, daria mais garantias mas custa uma mensagem a mais por plano.
- **A central serve os pedidos pela ordem de chegada**, nao por prioridade. A prioridade so e respeitada porque o Coordinator envia os pedidos ja ordenados e o topico `energy.central` tem 1 particao.
- **Estado da central em memoria**: um reinicio perde a energia guardada e os pedidos ja respondidos. Foi uma simplificacao assumida (detalhes do armazenamento da central, corte nº 5 do plano de accao).
- **Um so broker Kafka**: sem tolerancia a falha do broker. Com o Kafka parado, os produtores bloqueiam no maximo 3 s por envio e os nos continuam a responder por REST.
- **A impressao digital do plano usa 0,01 kW**: perto de a bateria encher ou chegar a reserva minima podem sair alguns planos seguidos.
- O enunciado fala em classe `PriorityPolicy`; aqui a prioridade esta em dois sitios pequenos: a ordenacao dos nos em `DefaultAllocationPolicy` e a escolha do dispositivo a cortar em `LoadShedder`.

## 5. Escalabilidade e monitorizacao

- Acrescentar um no nao altera codigo: `scripts/novo-no.ps1 -NodeId node-e -Port 8105`. Os eventos novos distribuem-se pelas 3 particoes pela chave.
- Se o Coordinator ficasse lento, aumentavam-se as particoes de `energy.telemetry` e os consumidores concorrentes. O gargalo seguinte e o `AllocationService`, que decide numa unica thread (o algoritmo foi testado com 200 nos).
- Monitorizacao: Kafka UI (topicos, particoes, mensagens, grupos), painel do Coordinator (estado, plano, historico de alocacoes, registo de operacoes) e `GET /api/state` em cada componente.
