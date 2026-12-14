# Plataforma distribuida de partilha de energia

Projecto de Sistemas Distribuidos e Paralelos II.

## Estrutura

| Pasta | Conteudo |
|---|---|
| common | Contratos partilhados: envelope, tipos de eventos, topicos, snapshot do no, relogio simulado |
| consumer-node | Consumer Node (varias instancias, configuradas por variaveis de ambiente) |
| coordinator | Coordinator (estado global, duplicados e atrasados, excedentes e defices, painel) |
| central | Production and Reserve Central |
| scripts | Scripts de apoio (exemplo do enunciado, novo no, reenvio de eventos) |
| docs | Documentacao, testes e teste de falhas (contratos e diagramas: dia 6) |

## Portas

| Componente | Porta |
|---|---|
| Kafka (computador) | 9092 |
| Kafka UI | 8090 |
| consumer-node A, B, C, D | 8101, 8102, 8103, 8104 |
| coordinator | 8200 |
| central | 8300 |

## Arrancar

### Tudo em Docker (o que se entrega)

```
docker compose up -d --build
```

Sobe o Kafka (KRaft), cria os 5 topicos, o Kafka UI (http://localhost:8090), o Coordinator, a central e tres nos
(`node-a`, `node-b`, `node-c`). A primeira vez demora porque compila os modulos dentro do Docker.

- Parar um no (demo 10): `docker compose stop node-b` e `docker compose start node-b`.
- Acrescentar um no novo sem alterar codigo: `.\scripts\novo-no.ps1 -NodeId node-d -Port 8104` (ou `./scripts/novo-no.sh node-d 8104`).
- Exemplo do enunciado (+5, -3, +4, -3): arrancar o `node-d` e correr `.\scripts\exemplo-enunciado.ps1`.
- Ver logs: `docker compose logs -f coordinator`. Parar tudo: `docker compose down` (acrescentar `-v` apaga tambem os dados).

### Desenvolvimento no IntelliJ

1. `docker compose up -d kafka kafka-init kafka-ui` (so a infraestrutura).
2. Arrancar `CoordinatorApplication`, `CentralApplication` e uma ou mais `ConsumerNodeApplication`.
3. Cada no extra usa a mesma classe com variaveis de ambiente diferentes, por exemplo `NODE_ID=node-b;PORT=8102`.

Nao corras ao mesmo tempo os componentes no IntelliJ e no Docker: usam as mesmas portas.

## Testes

`mvn test` na raiz. Descricao dos testes, teste de carga (20 nos) e teste de duplicados em [docs/testes.md](docs/testes.md);
roteiro do teste de falhas em [docs/teste-de-falhas.md](docs/teste-de-falhas.md).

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
