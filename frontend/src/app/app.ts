import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { ApiService } from './api.service';
import { TelemetryHistoryService } from './telemetry-history.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
})
export class App {
  private readonly api = inject(ApiService);

  /** Arranca já a recolha da curva de despacho, para o gráfico da central ter histórico. */
  private readonly history = inject(TelemetryHistoryService);

  /** Os nós que o Coordinator conhece: o menu acompanha a rede sem configuração. */
  protected readonly network = toSignal(this.api.network$);

  protected led(status: string, classification: string): string {
    if (status !== 'AVAILABLE') {
      return 'down';
    }
    return classification === 'SURPLUS' ? 'surplus' : classification === 'DEFICIT' ? 'deficit' : 'balanced';
  }
}
