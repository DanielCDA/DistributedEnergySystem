import { DecimalPipe } from '@angular/common';
import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ApiService } from '../api.service';
import { TelemetryHistoryService } from '../telemetry-history.service';

const CHART = { w: 760, h: 280, left: 46, right: 16, top: 18, bottom: 34 };

/** Production and Reserve Central: produção, limite de fornecimento, reserva e curva de despacho. */
@Component({
  selector: 'app-central',
  imports: [DecimalPipe],
  templateUrl: './central.html',
  styleUrl: './central.css',
})
export class CentralPage {
  private readonly api = inject(ApiService);
  private readonly history = inject(TelemetryHistoryService);

  protected readonly central = toSignal(this.api.pollCentral());
  protected readonly chart = CHART;

  /** Reserva segmentada: protegida (até à reserva mínima), utilizável e espaço livre, em % da capacidade. */
  protected readonly segments = computed(() => {
    const c = this.central()?.data;
    if (!c || c.storageCapacityKwh <= 0) {
      return null;
    }
    const cap = c.storageCapacityKwh;
    const protectedKwh = Math.min(c.storedKwh, c.minReserveKwh);
    const usableKwh = Math.max(c.storedKwh - c.minReserveKwh, 0);
    const freeKwh = Math.max(cap - c.storedKwh, 0);
    return {
      protectedPct: (protectedKwh / cap) * 100,
      usablePct: (usableKwh / cap) * 100,
      freePct: (freeKwh / cap) * 100,
      reservePct: (c.minReserveKwh / cap) * 100,
      fillPct: (c.storedKwh / cap) * 100,
      protectedKwh,
      usableKwh,
      freeKwh,
    };
  });

  /** Curva de despacho das últimas horas simuladas (recolhidas desde que a interface abriu). */
  protected readonly plot = computed(() => {
    const samples = this.history.samples();
    if (samples.length < 2) {
      return null;
    }
    const innerW = CHART.w - CHART.left - CHART.right;
    const innerH = CHART.h - CHART.top - CHART.bottom;
    const max = Math.max(1, ...samples.flatMap((s) => [s.productionKw, s.supplyLimitKw, s.demandKw, s.grantedKwh])) * 1.15;
    const step = innerW / 24; // eixo fixo de 24 horas
    const x = (i: number) => CHART.left + step / 2 + i * step;
    const y = (v: number) => CHART.top + innerH - (v / max) * innerH;
    const line = (pick: (s: (typeof samples)[number]) => number) =>
      samples.map((s, i) => `${i === 0 ? 'M' : 'L'} ${x(i).toFixed(1)} ${y(pick(s)).toFixed(1)}`).join(' ');

    const production = line((s) => s.productionKw);
    const last = samples.length - 1;
    const baseY = CHART.top + innerH;
    return {
      production,
      productionArea: `${production} L ${x(last).toFixed(1)} ${baseY} L ${x(0).toFixed(1)} ${baseY} Z`,
      limit: line((s) => s.supplyLimitKw),
      demand: line((s) => s.demandKw),
      bars: samples.map((s, i) => ({
        x: x(i) - Math.min(step * 0.6, 18) / 2,
        y: y(s.grantedKwh),
        w: Math.min(step * 0.6, 18),
        h: baseY - y(s.grantedKwh),
      })),
      ticks: [0, 0.25, 0.5, 0.75, 1].map((f) => ({ y: CHART.top + innerH - f * innerH, label: (f * max).toFixed(1) })),
      labels: samples.map((s, i) => ({ x: x(i), text: `${s.hour}h`, show: i % 2 === 0 || i === last })),
      baseY,
      count: samples.length,
    };
  });
}
