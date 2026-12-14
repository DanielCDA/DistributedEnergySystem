import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { ApiService } from '../api.service';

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

  protected readonly metrics = computed(() => {
    const m = this.network()?.data?.metrics ?? {};
    return [
      { label: 'Recebidos', value: m['received'] ?? 0 },
      { label: 'Processados', value: m['processed'] ?? 0 },
      { label: 'Duplicados descartados', value: m['duplicatesDiscarded'] ?? 0 },
      { label: 'Atrasados descartados', value: m['staleDiscarded'] ?? 0 },
    ];
  });

  protected entries(map: Record<string, number> | undefined): { node: string; kw: number }[] {
    return Object.entries(map ?? {}).map(([node, kw]) => ({ node, kw }));
  }
}
