/**
 * Proxy do `ng serve` (desenvolvimento). No Docker faz este papel o nginx (ver nginx.conf).
 * O browser fala sempre com o mesmo endereço e o proxy reencaminha para os componentes em localhost:
 *
 *   /coordinator/...    -> Coordinator  (8200)
 *   /central/...        -> Central      (8300)
 *   /nodes/<nodeId>/... -> Consumer Node com esse identificador
 *
 * Portas dos nós, por omissão: node-a 8101, node-b 8102, ... node-h 8108.
 * Para outros nós: NODE_PORTS="node-x=9001,node-y=9002" npm start
 */
const nodes = {};
'abcdefgh'.split('').forEach((letter, i) => {
  nodes[`node-${letter}`] = 8101 + i;
});
(process.env.NODE_PORTS || '')
  .split(',')
  .filter(Boolean)
  .forEach((pair) => {
    const [id, port] = pair.split('=');
    nodes[id.trim()] = Number(port);
  });

const proxy = {
  '/coordinator/': {
    target: 'http://localhost:8200',
    secure: false,
    pathRewrite: { '^/coordinator': '' },
  },
  '/central/': {
    target: 'http://localhost:8300',
    secure: false,
    pathRewrite: { '^/central': '' },
  },
};

for (const [id, port] of Object.entries(nodes)) {
  proxy[`/nodes/${id}/`] = {
    target: `http://localhost:${port}`,
    secure: false,
    pathRewrite: { [`^/nodes/${id}`]: '' },
  };
}

module.exports = proxy;
