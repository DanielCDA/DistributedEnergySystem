# Plataforma distribuida de partilha de energia

Projecto de Sistemas Distribuidos e Paralelos II.

## Estrutura

| Pasta | Conteudo |
|---|---|
| common | Contratos partilhados: envelope, tipos de eventos, topicos, snapshot do no, relogio simulado |
| consumer-node | Consumer Node (varias instancias, configuradas por variaveis de ambiente) |
| coordinator | Coordinator (estado global, duplicados e atrasados, excedentes e defices, painel) |
| central | Production and Reserve Central |
| frontend | Interface **Angular** (painel da rede, central e gestao de cada no); em Docker e servida por nginx, que tambem faz de proxy |
| scripts | Scripts de apoio (exemplo do enunciado, novo no, reenvio de eventos) |
| docs | Documentacao, testes e teste de falhas (contratos e diagramas: dia 6) |

## Portas

| Componente | Porta |
|---|---|
| Kafka (computador) | 9092 |
| Kafka UI | 8090 |
| **Interface Angular** | **4200** |
| consumer-node A, B, C, D (API; dentro do Docker escutam todos na 8080) | 8101, 8102, 8103, 8104 |
| coordinator | 8200 |
| central | 8300 |

## Arrancar

### Tudo em Docker (o que se entrega)

```
docker compose up -d --build
```

Sobe o Kafka (KRaft), cria os 5 topicos, o Kafka UI (http://localhost:8090), o Coordinator, a central, tres nos
(`node-a`, `node-b`, `node-c`) e a **interface Angular em http://localhost:4200**. A primeira vez demora porque compila os modulos dentro do Docker.

- Parar um no (demo 10): `docker compose stop node-b` e `docker compose start node-b`.
- Acrescentar um no novo sem alterar codigo: `.\scripts\novo-no.ps1 -NodeId node-d -Port 8104` (ou `./scripts/novo-no.sh node-d 8104`).
- Exemplo do enunciado (+5, -3, +4, -3): arrancar o `node-d` e correr `.\scripts\exemplo-enunciado.ps1`.
- Ver logs: `docker compose logs -f coordinator`. Parar tudo: `docker compose down` (acrescentar `-v` apaga tambem os dados).

### Desenvolvimento no IntelliJ

1. `docker compose up -d kafka kafka-init kafka-ui` (so a infraestrutura).
2. Arrancar `CoordinatorApplication`, `CentralApplication` e uma ou mais `ConsumerNodeApplication`.
3. Cada no extra usa a mesma classe com variaveis de ambiente diferentes, por exemplo `NODE_ID=node-b;PORT=8102`.
4. Interface Angular (precisa de Node.js 22 ou superior): `cd frontend`, `npm install` e `npm start`; abre em http://localhost:4200.
   O proxy do `ng serve` (`frontend/proxy.conf.js`) liga ao Coordinator (8200), a central (8300) e aos nos `node-a` a `node-h` nas portas 8101 a 8108.
   Para outros nos: `NODE_PORTS="node-x=9001" npm start`.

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

## Interface (Angular)

http://localhost:4200

| Rota | Conteudo |
|---|---|
| `/` | Rede: totais, nos, plano de alocacao, historico, eventos processados e operacoes (dados do Coordinator) |
| `/nos/node-a` | Gestao de um no: balanco, hora simulada, plano em vigor, dispositivos (adicionar, editar, activar, desactivar, remover) |
| `/central` | Production and Reserve Central: producao, limite de fornecimento e reserva |

O menu mostra os nos que o Coordinator conhece, por isso um no novo aparece sem configurar nada.
As APIs REST continuam acessiveis directamente (por exemplo `http://localhost:8101/api/devices`), usadas pelos scripts.

## Documentacao

| Documento | Conteudo |
|---|---|
| [docs/contratos-kafka.md](docs/contratos-kafka.md) | Topicos, eventos, chaves, payloads e regras de processamento |
| [docs/diagramas.md](docs/diagramas.md) | Arquitectura, implantacao, modelo de dominio e sequencias (Mermaid) |
| [docs/documentacao-tecnica.md](docs/documentacao-tecnica.md) | Decisoes, justificacoes e limitacoes conhecidas |
| [docs/guiao-demos.md](docs/guiao-demos.md) | Guiao passo a passo das 10 demonstracoes |
| [docs/testes.md](docs/testes.md) | Testes JUnit, teste de carga e de duplicados |
| [docs/teste-de-falhas.md](docs/teste-de-falhas.md) | Roteiro do teste de falhas |
| [docs/defesa.md](docs/defesa.md) | Perguntas, alteracoes ao vivo e ensaio |
| [docs/uso-de-ia.md](docs/uso-de-ia.md) | Uso de IA por componente |
