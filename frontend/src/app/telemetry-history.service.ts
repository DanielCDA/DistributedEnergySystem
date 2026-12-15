import { Injectable, inject, signal } from '@angular/core';
import { combineLatest } from 'rxjs';
import { ApiService } from './api.service';

/** Uma amostra por hora simulada (tick da central). */
export interface DispatchSample {
  tick: number;
  hour: number;
  productionKw: number;
  supplyLimitKw: number;
  demandKw: number;
  grantedKwh: number;
}

/**
 * Curva de despacho da central, construída no browser.
 *
 * A central não guarda histórico: este serviço junta, a cada leitura periódica, a produção e o limite
 * da central com o défice da rede (Coordinator) e guarda as últimas 24 horas simuladas.
 * Começa a recolher quando a aplicação abre; não chama nenhum endpoint novo.
 */
@Injectable({ providedIn: 'root' })
export class TelemetryHistoryService {
  private static readonly MAX = 24;

  private readonly api = inject(ApiService);
  readonly samples = signal<DispatchSample[]>([]);

  constructor() {
    combineLatest([this.api.pollCentral(), this.api.network$]).subscribe(([central, network]) => {
      const c = central.data;
      if (!c) {
        return;
      }
      const sample: DispatchSample = {
        tick: c.tick,
        hour: ((c.tick % 24) + 24) % 24,
        productionKw: c.productionKw,
        supplyLimitKw: c.supplyLimitKw,
        demandKw: network.data?.totalDeficitKw ?? 0,
        // o fornecido cresce ao longo do tick: guarda-se o maior valor visto
        grantedKwh: c.grantedThisTickKwh,
      };
      this.samples.update((list) => {
        const last = list[list.length - 1];
        if (last && last.tick === sample.tick) {
          const merged = { ...sample, grantedKwh: Math.max(last.grantedKwh, sample.grantedKwh), demandKw: Math.max(last.demandKw, sample.demandKw) };
          return [...list.slice(0, -1), merged];
        }
        return [...list, sample].slice(-TelemetryHistoryService.MAX);
      });
    });
  }
}
