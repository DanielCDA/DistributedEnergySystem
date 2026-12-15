import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { ApiService, describeError } from '../api.service';
import { NodeState, PlannedAllocation } from '../models';

/** Posição de um nó no diagrama e a energia que troca com o Coordinator no plano em vigor. */
interface TopoNode {
  node: NodeState;
  x: number;
  y: number;
  /** Excedente que o nó entrega ao Coordinator. */
  giveKw: number;
  /** Energia que o Coordinator entrega ao nó (reserva do Coordinator + central + carga de bateria). */
  getKw: number;
  /** Linha nó → Coordinator e linha Coordinator → nó (afastadas quando há as duas). */
  give: { x1: number; y1: number; x2: number; y2: number; lx: number; ly: number } | null;
  get: { x1: number; y1: number; x2: number; y2: number; lx: number; ly: number } | null;
}

const VIEW_W = 800;
const VIEW_H = 480;
const CX = VIEW_W / 2;
const CY = VIEW_H / 2;
/** Caixa da central, no canto superior esquerdo do diagrama. */
const CENTRAL = { x: 24, y: 24, w: 150, h: 54 };

/** Painel do Coordinator: topologia, estado da rede, plano de alocação, histórico e registo de operações. */
@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, DecimalPipe, DatePipe],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css',
})
export class Dashboard {
  private readonly api = inject(ApiService);

  protected readonly network = toSignal(this.api.network$);
  protected readonly plan = toSignal(this.api.pollPlan());
  protected readonly history = toSignal(this.api.pollAllocations(15));
  protected readonly operations = toSignal(this.api.pollOperations(20));
  protected readonly removedNodes = toSignal(this.api.pollRemovedNodes());
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);

  protected readonly view = { w: VIEW_W, h: VIEW_H, cx: CX, cy: CY, central: CENTRAL };

  /** Nó escolhido no mapa; sem escolha, o primeiro. */
  private readonly selectedId = signal<string | null>(null);

  protected readonly metrics = computed(() => {
    const m = this.network()?.data?.metrics ?? {};
    return [
      { label: 'Recebidos', value: m['received'] ?? 0 },
      { label: 'Processados', value: m['processed'] ?? 0 },
      { label: 'Duplicados descartados', value: m['duplicatesDiscarded'] ?? 0 },
      { label: 'Atrasados descartados', value: m['staleDiscarded'] ?? 0 },
      { label: 'Ignorados (nós eliminados)', value: m['removedIgnored'] ?? 0 },
    ];
  });

  // ---------------------------------------------------------------- topologia

  private readonly allocations = computed<PlannedAllocation[]>(() => this.plan()?.data?.allocations ?? []);

  private sum(type: string, match: (a: PlannedAllocation) => boolean): number {
    return this.allocations().filter((a) => a.type === type && match(a)).reduce((t, a) => t + a.powerKw, 0);
  }

  /** Reserva do Coordinator no plano em vigor: o que recebeu, o que entregou e o que ficou sem destino. */
  protected readonly pool = computed(() => {
    const received = this.sum('SURPLUS_TO_COORDINATOR', () => true);
    const delivered = this.sum('COORDINATOR_SUPPLY', () => true);
    const charged = this.sum('BATTERY_CHARGE', (a) => a.fromNodeId === 'coordinator');
    const central = this.sum('CENTRAL_SUPPLY', () => true);
    return { received, delivered, charged, central, unused: Math.max(received - delivered - charged, 0) };
  });

  /** Os nós num anel à volta do Coordinator, pela ordem alfabética (posições estáveis). */
  protected readonly topoNodes = computed<TopoNode[]>(() => {
    const nodes = this.network()?.data?.nodes ?? [];
    const n = nodes.length;
    const rx = n <= 2 ? 250 : 300;
    const ry = 175;
    return nodes.map((node, i) => {
      const angle = -Math.PI / 2 + (2 * Math.PI * i) / Math.max(n, 1) + (n === 2 ? Math.PI / 2 : 0);
      const x = CX + rx * Math.cos(angle);
      const y = CY + ry * Math.sin(angle);
      const id = node.nodeId;
      const giveKw = this.sum('SURPLUS_TO_COORDINATOR', (a) => a.fromNodeId === id);
      const getKw =
        this.sum('COORDINATOR_SUPPLY', (a) => a.toNodeId === id) +
        this.sum('CENTRAL_SUPPLY', (a) => a.toNodeId === id) +
        this.sum('BATTERY_CHARGE', (a) => a.toNodeId === id && a.fromNodeId === 'coordinator');
      // Com as duas linhas, cada uma afasta-se 7 unidades para o seu lado
      const both = giveKw > 0 && getKw > 0;
      const len = Math.hypot(x - CX, y - CY) || 1;
      const nx = (-(y - CY) / len) * (both ? 7 : 0);
      const ny = ((x - CX) / len) * (both ? 7 : 0);
      const line = (sign: number, fromNode: boolean) => {
        const ox = nx * sign;
        const oy = ny * sign;
        const a = { x: x + ox, y: y + oy };
        const b = { x: CX + ox, y: CY + oy };
        const [p1, p2] = fromNode ? [a, b] : [b, a];
        // etiqueta a 40% do caminho, do lado do nó, para não tapar o Coordinator
        const lx = x + (CX - x) * 0.4 + ox * 5;
        const ly = y + (CY - y) * 0.4 + oy * 5;
        return { x1: p1.x, y1: p1.y, x2: p2.x, y2: p2.y, lx, ly };
      };
      return {
        node, x, y, giveKw, getKw,
        give: giveKw > 0 ? line(1, true) : null,
        get: getKw > 0 ? line(-1, false) : null,
      };
    });
  });

  protected readonly selected = computed<NodeState | null>(() => {
    const nodes = this.network()?.data?.nodes ?? [];
    const id = this.selectedId();
    return nodes.find((n) => n.nodeId === id) ?? nodes[0] ?? null;
  });

  /** Alocações do plano que envolvem o nó seleccionado. */
  protected readonly selectedAllocations = computed(() => {
    const id = this.selected()?.nodeId;
    return this.allocations().filter((a) => a.fromNodeId === id || a.toNodeId === id);
  });

  protected select(nodeId: string): void {
    this.selectedId.set(nodeId);
  }

  protected tone(n: NodeState): string {
    if (n.status !== 'AVAILABLE') {
      return 'down';
    }
    return n.classification === 'SURPLUS' ? 'surplus' : n.classification === 'DEFICIT' ? 'deficit' : 'balanced';
  }

  protected situation(classification: string): string {
    return classification === 'SURPLUS' ? 'Excedente' : classification === 'DEFICIT' ? 'Défice' : 'Equilibrado';
  }

  protected signed(kw: number): string {
    const value = Math.round(kw * 100) / 100;
    return (value > 0 ? '+' : '') + value.toLocaleString('pt-PT', { maximumFractionDigits: 2 });
  }

  // ---------------------------------------------------------------- acções

  protected removeNode(nodeId: string): void {
    if (!confirm(`Eliminar o nó ${nodeId} da rede? Deixa de aparecer, mesmo que continue a correr.`)) {
      return;
    }
    this.api.removeNode(nodeId).subscribe({
      next: () => this.message.set({ ok: true, text: `Nó ${nodeId} eliminado.` }),
      error: (err) => this.message.set({ ok: false, text: describeError(err) }),
    });
  }

  protected readmitNode(nodeId: string): void {
    this.api.readmitNode(nodeId).subscribe({
      next: () => this.message.set({ ok: true, text: `Nó ${nodeId} readmitido: aparece quando enviar o próximo estado.` }),
      error: (err) => this.message.set({ ok: false, text: describeError(err) }),
    });
  }

  protected entries(map: Record<string, number> | undefined): { node: string; kw: number }[] {
    return Object.entries(map ?? {}).map(([node, kw]) => ({ node, kw }));
  }
}
