# Interface Angular

Aplicacao de pagina unica (Angular, componentes standalone, signals e RxJS) para ver a rede e gerir os nos.

| Rota | Pagina |
|---|---|
| `/` | Rede: totais, nos, plano de alocacao, historico, operacoes (Coordinator) |
| `/nos/:nodeId` | Gestao de um no: balanco, hora simulada, plano em vigor, dispositivos |
| `/central` | Production and Reserve Central |

## Estrutura

```
src/app/
  api.service.ts     unico ponto de contacto com o backend (leituras de 2 em 2 s e accoes)
  models.ts          formatos das respostas das APIs
  app.ts / app.html  menu (os nos vem do Coordinator) e router
  dashboard/         painel da rede
  node/              gestao de um no (formulario de dispositivos)
  central/           central
proxy.conf.js        proxy do ng serve (desenvolvimento)
nginx.conf           proxy e servidor de ficheiros (Docker)
```

O browser nunca fala directamente com os componentes: usa `/coordinator/...`, `/central/...` e
`/nodes/<nodeId>/...`, e o proxy reencaminha. Nao ha CORS e um no novo funciona sem alterar nada.

## Desenvolvimento

Com o Kafka, o Coordinator, a central e os nos a correr (no IntelliJ ou em Docker):

```
npm install
npm start          # http://localhost:4200
```

O proxy assume o Coordinator na 8200, a central na 8300 e os nos `node-a` a `node-h` nas portas 8101 a 8108.
Outros nos: `NODE_PORTS="node-x=9001,node-y=9002" npm start`.

## Producao

`npm run build` gera `dist/frontend/browser`. Em Docker, `docker compose up -d --build` constroi e serve-o com nginx em http://localhost:4200.
