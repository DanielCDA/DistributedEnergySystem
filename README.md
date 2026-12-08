# Plataforma distribuida de partilha de energia

Projecto de Sistemas Distribuidos e Paralelos II.

## Estrutura

| Pasta | Conteudo |
|---|---|
| common | Contratos partilhados: envelope, tipos de eventos, topicos, snapshot do no, relogio simulado |
| consumer-node | Consumer Node (varias instancias, configuradas por variaveis de ambiente) |
| coordinator | Coordinator (estado global, duplicados e atrasados, excedentes e defices, painel) |
| central | Production and Reserve Central |
| scripts | Scripts de apoio (exemplo do enunciado) |
| docs | Documentacao, contratos e diagramas |

## Portas

| Componente | Porta |
|---|---|
| Kafka (computador) | 9092 |
| Kafka UI | 8090 |
| consumer-node A, B, C, D | 8101, 8102, 8103, 8104 |
| coordinator | 8200 |
| central | 8300 |

## Arrancar

1. `docker compose up -d` (Kafka, topicos e Kafka UI em http://localhost:8090)
2. No IntelliJ, arrancar `CoordinatorApplication`, `CentralApplication` e uma ou mais `ConsumerNodeApplication`.
3. Cada no extra usa a mesma classe com variaveis de ambiente diferentes, por exemplo `NODE_ID=node-b;PORT=8102`.

## Variaveis de ambiente do Consumer Node

| Variavel | Por omissao | Para que serve |
|---|---|---|
| NODE_ID | node-a | Identificador do no (tambem da nome a base de dados) |
| PORT | 8101 | Porta HTTP |
| NODE_PRIORITY | 3 | Prioridade do no, de 1 a 5 (5 = critico) |
| SIM_FIXED_HOUR | 12 | Hora simulada fixa; -1 para o relogio andar |
| SIM_SECONDS_PER_HOUR | 10 | Segundos reais por hora simulada |

## Paginas

- Consumer Node: http://localhost:8101 (gestao de dispositivos)
- Coordinator: http://localhost:8200 (estado da rede e operacoes)
- Central: http://localhost:8300/api/state
