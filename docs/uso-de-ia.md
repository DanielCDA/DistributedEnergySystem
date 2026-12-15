# Uso de IA

O enunciado permite usar IA, mas exige identificar o que foi feito com ajuda e saber explica-lo.
**Este ficheiro e teu: preenche os campos entre parenteses rectos com a verdade antes de entregar.** Os campos "O que percebo" so tu os podes escrever: se nao consegues explicar uma linha, volta ao codigo antes de a assinares.

Ferramenta usada: Claude (Anthropic).

## Por componente

| Componente | Gerado ou revisto com ajuda de IA | O que escrevi eu | O que percebo e sei explicar |
|---|---|---|---|
| Estrutura do repositorio, `docker-compose.yml` (Kafka, Kafka UI, topicos) | [preencher] | [preencher] | [preencher] |
| Envelope e contratos comuns (`common`) | [preencher] | [preencher] | [preencher] |
| Consumer Node (dispositivos, balanco, API, H2) | [preencher] | [preencher] | [preencher] |
| Interface Angular (`frontend`: paginas, servico de API, proxy `proxy.conf.js` e `nginx.conf`) | Sim, escrita com o Claude | [preencher] | [preencher] |
| Coordinator: ingestao, duplicados, atrasados, estado global | [preencher] | [preencher] | [preencher] |
| Coordinator: alocacao (`AllocationPolicy`, duas fases, central, prioridades) | [preencher] | [preencher] | [preencher] |
| Central | [preencher] | [preencher] | [preencher] |
| Analise do projecto na etapa 4: detectou a falta do listener de confirmacoes (`AllocationConfirmationListener`) e outras correccoes (`TelemetryProcessor`, `DeduplicationService`, `CentralListener`, `DeviceController`, `/api/plan`, ofertas e pedidos de mercado) | Sim, analise e correccoes feitas com o Claude | [preencher] | [preencher] |
| Falhas: `FailureDetector`, cancelamento de alocacoes, recuperacao do no | Sim, implementado com o Claude | [preencher] | [preencher] |
| Testes JUnit, `LoadGenerator`, scripts, Dockerfile e Compose final | Sim, escritos com o Claude | [preencher] | [preencher] |
| Documentacao (contratos, diagramas, documentacao tecnica, guiao, defesa) | Sim, rascunhos feitos com o Claude e conferidos com o codigo | [preencher] | [preencher] |

## Como usei a IA (em frases tuas)

 Pedi uma analise do codigo, copiei as correccoes e testei. Também foi util na construção 
 do plano de execução do projecto construindo um esqueleto e escrevi a logica de alocacao.
 Sem esquecer que embroa modifiquei alguns dizeres nos docs a ia foi util a gerar esses 
 sdocumentos minimizando o tempo.

## Verificacao

- Testes executados por mim: [preencher: `mvn test`, resultado]
- Demonstracoes ensaiadas por mim: [preencher]
- Coisas que a IA fez e que tive de corrigir: [preencher]
