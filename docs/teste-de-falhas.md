# Teste de falhas

Para cada falha: o que fazer, o que **se espera** (segundo o codigo) e uma coluna **Observado** para preencheres
quando correres o teste. Nao preenchas a coluna sem o ter feito: e isso que vais mostrar na defesa.

Rede completa a correr: `docker compose up -d --build`. Interface Angular em http://localhost:4200 (a API do Coordinator tambem em http://localhost:8200), Kafka UI em http://localhost:8090.
Ver os logs de um componente: `docker compose logs -f coordinator`.

## 1. Parar um no (demo 10)

| Passo | Comando | Esperado | Observado |
|---|---|---|---|
| Parar | `docker compose stop node-b` | Ao fim de 6 a 7 s sem sinais: operacao `NODE_UNAVAILABLE` no registo; `node-b` aparece `UNAVAILABLE` e sai dos totais; evento `ENERGY_NODE_UNAVAILABLE` em `energy.health`; alocacoes do no passam a `CANCELLED`; novo plano proposto so com os restantes nos | |
| Arrancar | `docker compose start node-b` | Em poucos segundos o no volta a enviar telemetria: operacao `NODE_RECOVERED`, `AVAILABLE`, evento `ENERGY_NODE_RECOVERED`, e um plano novo que o inclui. Os dispositivos continuam la (base H2 no volume) | |

## 2. Parar o Coordinator

| Passo | Comando | Esperado | Observado |
|---|---|---|---|
| Parar | `docker compose stop coordinator` | Os nos continuam a funcionar e a publicar (o Kafka guarda os eventos). Nao ha novos planos nem deteccao de falhas | |
| Arrancar | `docker compose start coordinator` | Retoma do offset onde parou (at-least-once) e processa o que ficou por ler; duplicados sao ignorados porque os `eventId` ja vistos estao na base de dados; o estado global recompoe-se em ate 5 s com a telemetria periodica dos nos | |

## 3. Parar o Kafka

| Passo | Comando | Esperado | Observado |
|---|---|---|---|
| Parar | `docker compose stop kafka` | Os produtores bloqueiam no maximo 3 s por envio (`max.block.ms`) e registam erro; a gestao dos nos pela interface continua a funcionar (a API REST e a base H2 nao dependem do Kafka); sem eventos, o Coordinator deixa de receber heartbeats e acaba por marcar todos os nos como indisponiveis | |
| Arrancar | `docker compose start kafka` | Consumidores e produtores reconectam; os nos voltam a enviar telemetria e o Coordinator recupera-os (`NODE_RECOVERED`) | |

## 4. Parar a central

| Passo | Comando | Esperado | Observado |
|---|---|---|---|
| Parar | `docker compose stop central` | Os pedidos ficam sem resposta; o defice que a central nao cobre continua como energia nao satisfeita e o no corta o dispositivo de menor prioridade | |
| Arrancar | `docker compose start central` | Ignora pedidos com mais de 15 s (backlog) e volta a responder aos novos | |

## 5. Falha em massa

Executar o `LoadGenerator` (ver `testes.md`) e deixa-lo terminar: os 20 nos simulados sao declarados indisponiveis
quase ao mesmo tempo e o Coordinator continua a funcionar.
