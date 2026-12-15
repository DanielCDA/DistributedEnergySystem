import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { ApiService, describeError } from '../api.service';

/** Painel do Coordinator: estado da rede, plano de alocação, histórico e registo de operações. */
@Component({
  selector: 'app-dashboard',
  imports: [RouterLink, DecimalPipe, DatePipe],
  templateUrl: './dashboard.html',
})
export class Dashboard {
  private readonly api = inject(ApiService);

  protected readonly network = toSignal(this.api.network$);
  protected readonly plan = toSignal(this.api.pollPlan());
  protected readonly history = toSignal(this.api.pollAllocations(15));
  protected readonly operations = toSignal(this.api.pollOperations(20));
  protected readonly removedNodes = toSignal(this.api.pollRemovedNodes());
  protected readonly message = signal<{ ok: boolean; text: string } | null>(null);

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
