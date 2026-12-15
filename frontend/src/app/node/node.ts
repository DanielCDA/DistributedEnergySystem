import { DecimalPipe } from '@angular/common';
import { Component, computed, inject, input, signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { Observable, switchMap } from 'rxjs';
import { ApiService, describeError } from '../api.service';
import { Device, DeviceType, ProductionType } from '../models';

/** Campos do formulário (um só para os três tipos; cada tipo usa os seus). */
interface DeviceForm {
  name: string;
  type: DeviceType;
  powerKw: number;
  priority: number;
  usageStartHour: number | null;
  usageEndHour: number | null;
  dutyCycle: number;
  productionType: ProductionType;
  capacityKw: number;
  capacityKwh: number;
  storedKwh: number;
  minReserveKwh: number;
  chargeLimitKw: number;
  dischargeLimitKw: number;
}

function emptyForm(): DeviceForm {
  return {
    name: '',
    type: 'CONSUMPTION',
    powerKw: 1,
    priority: 3,
    usageStartHour: null,
    usageEndHour: null,
    dutyCycle: 1,
    productionType: 'SOLAR',
    capacityKw: 2,
    capacityKwh: 5,
    storedKwh: 2.5,
    minReserveKwh: 1,
    chargeLimitKw: 2,
    dischargeLimitKw: 2,
  };
}

/** Gestão de um Consumer Node: balanço, dispositivos, plano em vigor e hora simulada. */
@Component({
  selector: 'app-node',
  imports: [FormsModule, DecimalPipe],
  templateUrl: './node.html',
  styleUrl: './node.css',
})
export class NodePage {
  /** Vem da rota /nos/:nodeId (withComponentInputBinding). */
  readonly nodeId = input.required<string>();

  private readonly api = inject(ApiService);

  /** Sobe a cada alteração, para voltar a ler o nó logo, sem esperar pelos 2 s. */
  private readonly reload = signal(0);

  protected readonly node = toSignal(
    toObservable(computed(() => ({ id: this.nodeId(), reload: this.reload() }))).pipe(
      switchMap(({ id }) => this.api.pollNode(id)),
    ),
  );

  protected readonly message = signal<{ kind: 'ok' | 'err'; text: string } | null>(null);

  // Formulário: campos simples (ngModel). Quando editingId tem valor, o formulário edita esse dispositivo.
  protected form: DeviceForm = emptyForm();
  protected editingId: number | null = null;
  protected hour = 12;
  protected readonly priorities = [1, 2, 3, 4, 5];

  /**
   * O nó não diz se o relógio está fixo: guarda-se a última escolha feita aqui e, sem ela,
   * deduz-se da hora (um relógio em movimento tem horas fraccionárias).
   */
  private readonly clockChoice = signal<{ nodeId: string; moving: boolean } | null>(null);
  protected readonly clockMoving = computed(() => {
    const choice = this.clockChoice();
    if (choice && choice.nodeId === this.nodeId()) {
      return choice.moving;
    }
    const hour = this.node()?.data?.balance.simHour;
    return hour != null && Math.abs(hour - Math.round(hour)) > 0.001;
  });

  protected effectiveKw(deviceId: number): number {
    return this.node()?.data?.balance.devices.find((d) => d.id === deviceId)?.effectiveKw ?? 0;
  }

  protected describe(d: Device): string {
    switch (d.type) {
      case 'CONSUMPTION': {
        const window = d.usageStartHour == null && d.usageEndHour == null ? 'sempre' : `${d.usageStartHour}h–${d.usageEndHour}h`;
        return `${d.powerKw} kW · prioridade ${d.priority} · ${window} · ciclo ${d.dutyCycle}`;
      }
      case 'PRODUCTION':
        return `${d.productionType} · ${d.capacityKw} kW`;
      case 'STORAGE':
        return `${d.storedKwh}/${d.capacityKwh} kWh · reserva ${d.minReserveKwh} · carga ${d.chargeLimitKw} kW · descarga ${d.dischargeLimitKw} kW`;
    }
  }

  protected stateLabel(state: string): string {
    switch (state) {
      case 'ACTIVE':
        return 'Activo';
      case 'INACTIVE':
        return 'Inactivo';
      case 'SHED':
        return 'Cortado';
      case 'UNAVAILABLE':
        return 'Indisponível';
      default:
        return state;
    }
  }

  protected batteryState(setpointKw: number): string {
    return setpointKw > 0 ? 'carregando' : setpointKw < 0 ? 'descarregando' : 'parada';
  }

  protected signed(kw: number): string {
    const value = Math.round(kw * 100) / 100;
    return (value > 0 ? '+' : '') + value.toLocaleString('pt-PT', { maximumFractionDigits: 2 });
  }

  protected typeLabel(type: string): string {
    return type === 'CONSUMPTION' ? 'Consumo' : type === 'PRODUCTION' ? 'Produção' : 'Armazenamento';
  }

  // ---------------------------------------------------------------- acções

  protected submit(): void {
    const payload = this.payload();
    const id = this.editingId;
    const request = id === null ? this.api.addDevice(this.nodeId(), payload) : this.api.updateDevice(this.nodeId(), id, payload);
    this.run(request, id === null ? 'Dispositivo adicionado.' : 'Dispositivo actualizado.', () => this.resetForm());
  }

  protected edit(d: Device): void {
    this.editingId = d.id;
    this.form = {
      name: d.name,
      type: d.type,
      powerKw: d.powerKw,
      priority: d.priority,
      usageStartHour: d.usageStartHour,
      usageEndHour: d.usageEndHour,
      dutyCycle: d.dutyCycle,
      productionType: d.productionType ?? 'SOLAR',
      capacityKw: d.capacityKw,
      capacityKwh: d.capacityKwh,
      storedKwh: d.storedKwh,
      minReserveKwh: d.minReserveKwh,
      chargeLimitKw: d.chargeLimitKw,
      dischargeLimitKw: d.dischargeLimitKw,
    };
    this.message.set(null);
  }

  protected resetForm(): void {
    this.form = emptyForm();
    this.editingId = null;
  }

  protected toggle(d: Device): void {
    const inactive = d.state === 'INACTIVE';
    this.run(
      inactive ? this.api.activateDevice(this.nodeId(), d.id) : this.api.deactivateDevice(this.nodeId(), d.id),
      inactive ? 'Dispositivo activado.' : 'Dispositivo desactivado.',
    );
  }

  protected remove(d: Device): void {
    if (confirm(`Remover "${d.name}"?`)) {
      this.run(this.api.deleteDevice(this.nodeId(), d.id), 'Dispositivo removido.');
    }
  }

  protected setHour(value: number): void {
    this.clockChoice.set({ nodeId: this.nodeId(), moving: value < 0 });
    this.run(this.api.setSimHour(this.nodeId(), value), value < 0 ? 'Relógio simulado em movimento.' : `Hora simulada fixada nas ${value}h.`);
  }

  // ---------------------------------------------------------------- auxiliares

  /** Só envia os campos do tipo escolhido. */
  private payload(): Partial<Device> {
    const f = this.form;
    const base = { name: f.name.trim(), type: f.type };
    switch (f.type) {
      case 'CONSUMPTION':
        return {
          ...base,
          powerKw: f.powerKw,
          priority: f.priority,
          usageStartHour: f.usageStartHour,
          usageEndHour: f.usageEndHour,
          dutyCycle: f.dutyCycle,
        };
      case 'PRODUCTION':
        return { ...base, productionType: f.productionType, capacityKw: f.capacityKw };
      case 'STORAGE':
        return {
          ...base,
          capacityKwh: f.capacityKwh,
          storedKwh: f.storedKwh,
          minReserveKwh: f.minReserveKwh,
          chargeLimitKw: f.chargeLimitKw,
          dischargeLimitKw: f.dischargeLimitKw,
        };
    }
  }

  private run(request: Observable<unknown>, okText: string, after?: () => void): void {
    request.subscribe({
      next: () => {
        after?.();
        this.message.set({ kind: 'ok', text: okText });
        this.reload.update((n) => n + 1);
      },
      error: (err) => this.message.set({ kind: 'err', text: describeError(err) }),
    });
  }
}
