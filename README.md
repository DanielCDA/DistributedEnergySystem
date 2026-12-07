# Plataforma distribuida de partilha de energia

Projecto de Sistemas Distribuidos e Paralelos II.

## Estrutura

| Pasta | Conteudo |
|---|---|
| common | Contratos partilhados: envelope, tipos de eventos e topicos |
| consumer-node | Consumer Node (varias instancias, configuradas por variaveis de ambiente) |
| coordinator | Coordinator |
| central | Production and Reserve Central |
| docs | Documentacao, contratos e diagramas |

## Dia 1: arrancar

1. `docker compose up -d` (Kafka, criacao dos topicos e Kafka UI em http://localhost:8090)
2. Abrir o `pom.xml` desta pasta no IntelliJ e arrancar `CoordinatorApplication` e `ConsumerNodeApplication`
3. `Invoke-RestMethod -Method Post http://localhost:8101/api/test-event`

## Portas

| Componente | Porta |
|---|---|
| Kafka (computador) | 9092 |
| Kafka UI | 8090 |
| consumer-node A, B, C | 8101, 8102, 8103 |
| coordinator | 8200 |
| central | 8300 |
