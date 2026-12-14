# Testes

Corre tudo com `mvn test` na raiz. Os testes unitarios nao precisam de Kafka, de Docker nem de Spring a arrancar.

## O que cada teste prova

| Classe | Modulo | O que prova |
|---|---|---|
| `BalanceServiceTest` | consumer-node | Balanco = producao - consumo; janela horaria; ciclo de utilizacao; dispositivo desligado; painel solar de noite; consumo cortado; **kW diferente de kWh** (a descarga da bateria limita-se pela energia disponivel acima da reserva) |
| `ProfileRulesTest` | consumer-node | Janelas normais e que passam a meia-noite; fim da janela exclusivo; producao solar, eolica e do gerador |
| `DefaultAllocationPolicyTest` | coordinator | Regra de alocacao: exemplo do enunciado (+5, -3, +4, -3), prioridades, central, bateria antes da central, carga da bateria |
| `GlobalStateTest` | coordinator | **Ordem**: sequence menor ou igual e descartada; sequences independentes por no; recuperacao de um no |
| `TelemetryProcessorTest` | coordinator | **Duplicado** ignorado (e sem novo anuncio); **atrasado** descartado; fora de ordem (1, 3, 2); excedente gera SURPLUS + OFFER, defice gera DEFICIT + REQUEST; um evento cujo processamento falha nao fica marcado como processado |
| `FailureDetectorTest` | coordinator | Limite de 6 s (exactamente 6000 ms nao declara, 6001 ms declara); nao anuncia duas vezes; heartbeats mantem o no vivo |
| `AllocationServiceFailureTest` | coordinator | Um no que cai cancela so as suas alocacoes; o plano seguinte ja nao o inclui; o no que volta e reincluido; confirmacao tardia de um plano cancelado e ignorada; plano confirma quando todos confirmam |
| `ConcurrencyAndLoadTest` | coordinator | 20 nos a emitir ao mesmo tempo sem perder eventos; eventos do mesmo no baralhados em 8 threads; reenvios em paralelo; algoritmo com 20 e com 200 nos (ninguem cede mais do que tem, todos os deficits ficam fechados, baterias dentro dos limites) |

## Teste de carga contra o Kafka real (20 nos simulados)

`LoadGenerator` (em `coordinator/src/test/java/.../LoadGenerator.java`) simula N nos sem arrancar N processos:
heartbeats, telemetria e confirmacao dos planos.

1. `docker compose up -d` (ou so o Kafka, se o Coordinator correr no IntelliJ).
2. Executar `LoadGenerator.main` no IntelliJ com os argumentos `20 60` (20 nos, 60 segundos).
3. Observar na interface (http://localhost:4200) os nos `node-sim-00` a `node-sim-19` e o plano; em http://localhost:8090 as particoes do `energy.telemetry`.
4. Quando o gerador termina, os 20 nos deixam de dar sinais e, passados cerca de 6 s, o Coordinator declara-os todos indisponiveis.

## Duplicados e atrasados com a rede a correr

`.\scripts\reenviar-evento.ps1 -Port 8101` faz o no reenviar o ultimo evento (duplicado) e publicar um evento
com sequence antiga (atrasado), e mostra os contadores do Coordinator antes e depois.
