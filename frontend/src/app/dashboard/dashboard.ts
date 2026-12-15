import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { ApiService, describeError } from '../api.service';
import { NodeState, PlannedAllocation } from '../models';

/** Posição de um nó no diagrama (coordenadas do viewBox). */
interface TopoNode {
  node: NodeState;
  x: number;
  y: number;
  /** Fornecimento da central a este nó no plano em vigor (0 = sem fluxo). */
  centralKw: number;
}

/** Transferência entre dois nós, desenhada como curva. */
interface TopoFlow {
  key: string;
  path: string;
  labelX: number;
  labelY: number;
  kw: number;
}

const VIEW_W = 800;
const VIEW_H = 480;
const CX = VIEW_W / 2;
const CY = VIEW_H / 2;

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

  protected readonly view = { w: VIEW_W, h: VIEW_H, cx: CX, cy: CY };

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

  /** Os nós num anel à volta da central, pela ordem alfabética (posições estáveis). */
  protected readonly topoNodes = computed<TopoNode[]>(() => {
    const nodes = this.network()?.data?.nodes ?? [];
    const n = nodes.length;
    const rx = n <= 2 ? 250 : 300;
    const ry = 175;
    return nodes.map((node, i) => {
      const angle = -Math.PI / 2 + (2 * Math.PI * i) / Math.max(n, 1) + (n === 2 ? Math.PI / 2 : 0);
      const centralKw = this.allocations()
        .filter((a) => a.type === 'CENTRAL_SUPPLY' && a.toNodeId === node.nodeId)
        .reduce((sum, a) => sum + a.powerKw, 0);
      return { node, x: CX + rx * Math.cos(angle), y: CY + ry * Math.sin(angle), centralKw };
    });
  });

  /** Transferências entre nós no plano em vigor: curva da origem para o destino. */
  protected readonly flows = computed<TopoFlow[]>(() => {
    const pos = new Map(this.topoNodes().map((t) => [t.node.nodeId, t]));
    return this.allocations()
      .filter((a) => a.type === 'TRANSFER' && pos.has(a.fromNodeId) && pos.has(a.toNodeId))
      .map((a, i) => {
        const from = pos.get(a.fromNodeId)!;
        const to = pos.get(a.toNodeId)!;
        // ponto de controlo: meio do segmento, puxado para fora da central (a curva não passa por ela)
        const mx = (from.x + to.x) / 2;
        const my = (from.y + to.y) / 2;
        const dx = mx - CX;
        const dy = my - CY;
        const len = Math.hypot(dx, dy) || 1;
        const bend = 90;
        const qx = mx + (dx / len) * bend;
        const qy = my + (dy / len) * bend;
        return {
          key: `${a.fromNodeId}-${a.toNodeId}-${i}`,
          path: `M ${from.x} ${from.y} Q ${qx} ${qy} ${to.x} ${to.y}`,
          // ponto da curva em t = 0,5
          labelX: 0.25 * from.x + 0.5 * qx + 0.25 * to.x,
          labelY: 0.25 * from.y + 0.5 * qy + 0.25 * to.y,
          kw: a.powerKw,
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
