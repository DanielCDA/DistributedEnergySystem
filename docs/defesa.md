# Preparacao da defesa

55 % da nota e perceber, defender e modificar. Treina cada resposta **em voz alta, sem olhar para o codigo.**

## 1. Perguntas e respostas curtas

**Porque e que a chave de particao e o `nodeId`?**
Mensagens com a mesma chave vao sempre para a mesma particao, e dentro de uma particao a ordem e garantida. Assim os eventos de cada no chegam por ordem ao mesmo consumidor. Entre nos nao ha ordem e o desenho nao depende dela.

**O que acontece se chegar o mesmo evento duas vezes? E se chegar um atrasado?**
Duplicado: o `eventId` ja esta guardado na base do Coordinator, e ignorado e contado (`DeduplicationService`). Atrasado: a `sequence` e menor ou igual a ultima vista desse no, e descartado e registado (`GlobalState.apply`). A telemetria e uma fotografia completa, por isso perder um evento intermedio nao estraga nada.

**Diferenca entre at-least-once e exactly-once, e como obtem o efeito de exactamente uma vez?**
At-least-once: pode haver repeticoes, nunca se perde nada (o offset so avanca depois de processar). Exactly-once: processar cada evento uma unica vez. Obtemos o efeito juntando at-least-once com idempotencia: duplicados ignorados por `eventId` e repeticoes por `sequence`. O produtor tem `acks=all` e `enable.idempotence=true`.

**Como garantem que duas alocacoes nao usam o mesmo excedente?**
So ha um decisor: `AllocationService.evaluate` e `synchronized` e a politica trabalha sobre uma fotografia do estado, decrementando o excedente de cada doador ao atribuir. Alem disso, cada no valida a proposta contra o seu estado actual antes de confirmar.

**O que acontece se o Coordinator cair?**
Os nos continuam a funcionar e a publicar; o Kafka guarda os eventos. Ao voltar, retoma do offset e recompoe o estado em ate 5 s com a telemetria periodica. Os `eventId` ja vistos estao na base de dados. Limitacao: so ha um Coordinator.

**E se o Kafka cair?**
Os produtores bloqueiam no maximo 3 s por envio e registam erro; as APIs e a gestao dos nos pela interface continuam a funcionar (H2 local). O Coordinator deixa de receber heartbeats e marca os nos como indisponiveis; ao voltar o Kafka, os nos voltam a emitir e recuperam.

**Porque 6 segundos para declarar um no indisponivel?**
O heartbeat e de 2 s; 6 s sao tres heartbeats seguidos em falta. Um so atraso nao derruba o no; mais tempo tornaria a rede lenta a reagir. E um compromisso entre falsos positivos e tempo de reaccao.

**Como distinguem kW de kWh no vosso modelo?**
O balanco e em kW (potencia num instante). A energia e kW x 1 hora simulada (`Sim.TICK_HOURS = 1`, uma hora simulada sao 10 s reais). Na bateria, o limite de descarga em kW e o minimo entre o limite de potencia e a energia utilizavel (kWh acima da reserva) a dividir por 1 hora.

**Como escala a solucao ao acrescentar nos?**
Sem mexer no codigo (`novo-no.ps1`); os eventos distribuem-se pelas particoes pela chave; o Coordinator tem consumidores concorrentes. O gargalo seguinte e o decisor unico da alocacao (testado com 200 nos).

**Como e que a interface Angular fala com os componentes?**
O browser so fala com um servidor (nginx no Docker, proxy do `ng serve` em desenvolvimento). O nginx reencaminha `/coordinator/` para o Coordinator, `/central/` para a central e `/nodes/<nodeId>/` para o contentor com esse nome na porta 8080. Assim nao ha CORS e um no novo funciona sem alterar a interface: o menu vem da lista de nos do Coordinator.

**Quem sobe os nos?**
Ninguem no backend. Sobe quem opera a rede (Compose ou `novo-no.ps1`). Um no novo anuncia-se pela telemetria e o Coordinator inclui-o (`NODE_REGISTERED`).

**Porque duas fases (proposta e confirmacao)?**
Porque o no e que conhece o seu estado real. Se a bateria nao consegue o que o plano pede, recusa e o Coordinator recalcula.

## 2. Alteracoes ao vivo: onde mexer

| Pedido do docente | Onde | O que fazer |
|---|---|---|
| Mudar a regra de alocacao (ex.: usar a bateria **antes** dos excedentes) | `DefaultAllocationPolicy` (ou nova classe que implemente `AllocationPolicy`) | Trocar de sitio os passos 3 (transferencias) e 4 (bateria) |
| Alterar uma prioridade | Interface (botao Editar em `/nos/node-a`) ou `PUT /api/devices/{id}`; ordem dos nos em `DefaultAllocationPolicy` (`receivers.sorted`) | Mudar o campo `priority`, ou inverter `Integer.compare(b.priority(), a.priority())` |
| Dispositivo cortado primeiro | `LoadShedder.apply` (`Comparator.comparingInt(Device::getPriority)`) | Mudar o criterio de ordenacao |
| Mudar o tempo de deteccao | `FailureDetector.TIMEOUT_MILLIS` e o `fixedRate` do heartbeat em `NodePublisher` | Mudar a constante (o teste `FailureDetectorTest` usa 6000) |
| Corrigir o tratamento de um duplicado | `DeduplicationService` e `TelemetryProcessor.process` | Mostrar com `scripts/reenviar-evento.ps1` |
| Novo tipo de dispositivo | `DeviceType`, `BalanceService` (o `switch`) e o formulario em `frontend/src/app/node/` | Acrescentar o caso e a sua formula |
| Velocidade do tempo simulado | Variavel `SIM_SECONDS_PER_HOUR` | Sem alterar codigo |
| Novo no | `scripts/novo-no.ps1` | Sem alterar codigo |

Depois de qualquer alteracao: `mvn test` para ver que testes mudam (a regra de alocacao tem `DefaultAllocationPolicyTest`).

## 3. Ensaio (marcar quando feito)

Primeiro ensaio (dia 6):
- [ ] Explicar a arquitectura em 2 minutos sem olhar para o codigo.
- [ ] Correr as 10 demos pelo guiao, medir o tempo total.
- [ ] Responder em voz alta a todas as perguntas da seccao 1.
- [ ] Fazer **duas** alteracoes ao vivo da seccao 2 (por exemplo, trocar a ordem bateria/excedente e a prioridade de corte), voltar a compilar e mostrar o efeito.
- [ ] Registar onde ficaste bloqueado: ______________________

Segundo ensaio (dia 7, depois do teste num clone limpo):
- [ ] Repetir tudo, com outra alteracao ao vivo.
- [ ] Verificar o `docs/uso-de-ia.md`: sabes explicar cada linha que la esta.
