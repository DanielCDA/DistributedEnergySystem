import { DecimalPipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ApiService } from '../api.service';

/** Production and Reserve Central: produção, limite de fornecimento e reserva. */
@Component({
  selector: 'app-central',
  imports: [DecimalPipe],
  templateUrl: './central.html',
})
export class CentralPage {
  private readonly api = inject(ApiService);
  protected readonly central = toSignal(this.api.pollCentral());
}
