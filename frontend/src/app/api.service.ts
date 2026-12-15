import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, catchError, forkJoin, map, of, shareReplay, switchMap, timer } from 'rxjs';
import {
  CentralState,
  Device,
  NetworkState,
  NodeBalance,
  NodePlan,
  OperationLog,
  Polled,
  PlanView,
  RemovedNode,
  StoredAllocation,
} from './models';

/**
 * Único ponto de contacto com o backend.
 *
 * O browser nunca fala directamente com os componentes: usa sempre o mesmo servidor (o nginx no Docker,
 * o proxy do `ng serve` em desenvolvimento), que reencaminha:
 *   /coordinator/...      -> Coordinator
 *   /central/...          -> Production and Reserve Central
 *   /nodes/<nodeId>/...   -> o Consumer Node com esse identificador
 * Assim não há problemas de CORS e um nó novo funciona sem alterar nada aqui.
 */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);

  private static readonly POLL_MS = 2000;

  /** Estado da rede, partilhado: o menu e o painel usam a mesma leitura periódica. */
  readonly network$: Observable<Polled<NetworkState>> = this.poll(() =>
    this.http.get<NetworkState>('/coordinator/api/state'),
  ).pipe(shareReplay({ bufferSize: 1, refCount: true }));

  // ---------------------------------------------------------------- leituras periódicas

  pollPlan(): Observable<Polled<PlanView>> {
    return this.poll(() => this.http.get<PlanView>('/coordinator/api/plan'));
  }

  pollAllocations(limit: number): Observable<Polled<StoredAllocation[]>> {
    return this.poll(() =>
      this.http.get<StoredAllocation[]>('/coordinator/api/allocations', {
        params: new HttpParams().set('limit', limit),
      }),
    );
  }

  pollOperations(limit: number): Observable<Polled<OperationLog[]>> {
    return this.poll(() =>
      this.http.get<OperationLog[]>('/coordinator/api/operations', {
        params: new HttpParams().set('limit', limit),
      }),
    );
  }

  pollRemovedNodes(): Observable<Polled<RemovedNode[]>> {
    return this.poll(() => this.http.get<RemovedNode[]>('/coordinator/api/nodes/removed'));
  }

  pollCentral(): Observable<Polled<CentralState>> {
    return this.poll(() => this.http.get<CentralState>('/central/api/state'));
  }

  pollNode(nodeId: string): Observable<Polled<{ balance: NodeBalance; devices: Device[]; plan: NodePlan }>> {
    return this.poll(() =>
      forkJoin({
        balance: this.http.get<NodeBalance>(`${this.node(nodeId)}/balance`),
        devices: this.http.get<Device[]>(`${this.node(nodeId)}/devices`),
        plan: this.http.get<NodePlan>(`${this.node(nodeId)}/plan`),
      }),
    );
  }

  // ---------------------------------------------------------------- gestão dos nós da rede (Coordinator)

  /** Elimina o nó da rede: deixa de aparecer, mesmo que continue a enviar eventos. */
  removeNode(nodeId: string): Observable<unknown> {
    return this.http.delete(`/coordinator/api/nodes/${encodeURIComponent(nodeId)}`);
  }

  /** Volta a aceitar um nó eliminado; aparece com a próxima telemetria que enviar. */
  readmitNode(nodeId: string): Observable<unknown> {
    return this.http.post(`/coordinator/api/nodes/${encodeURIComponent(nodeId)}/readmit`, {});
  }

  // ---------------------------------------------------------------- gestão de dispositivos de um nó

  addDevice(nodeId: string, device: Partial<Device>): Observable<Device> {
    return this.http.post<Device>(`${this.node(nodeId)}/devices`, device);
  }

  updateDevice(nodeId: string, id: number, device: Partial<Device>): Observable<Device> {
    return this.http.put<Device>(`${this.node(nodeId)}/devices/${id}`, device);
  }

  activateDevice(nodeId: string, id: number): Observable<Device> {
    return this.http.post<Device>(`${this.node(nodeId)}/devices/${id}/activate`, {});
  }

  deactivateDevice(nodeId: string, id: number): Observable<Device> {
    return this.http.post<Device>(`${this.node(nodeId)}/devices/${id}/deactivate`, {});
  }

  deleteDevice(nodeId: string, id: number): Observable<void> {
    return this.http.delete<void>(`${this.node(nodeId)}/devices/${id}`);
  }

  /** Hora simulada do nó (0 a 23); um valor negativo volta ao relógio em movimento. */
  setSimHour(nodeId: string, value: number): Observable<unknown> {
    return this.http.post(`${this.node(nodeId)}/sim/hour`, null, { params: new HttpParams().set('value', value) });
  }

  // ---------------------------------------------------------------- auxiliares

  private node(nodeId: string): string {
    return `/nodes/${encodeURIComponent(nodeId)}/api`;
  }

  /** Repete a leitura de 2 em 2 s; se falhar, devolve o erro em vez de rebentar o fluxo. */
  private poll<T>(source: () => Observable<T>): Observable<Polled<T>> {
    return timer(0, ApiService.POLL_MS).pipe(
      switchMap(() =>
        source().pipe(
          map((data): Polled<T> => ({ data })),
          catchError((err) => of<Polled<T>>({ error: describeError(err) })),
        ),
      ),
    );
  }
}

/** Texto de erro para mostrar ao utilizador. */
export function describeError(err: unknown): string {
  if (err instanceof HttpErrorResponse) {
    if (err.status === 0 || err.status === 502 || err.status === 503 || err.status === 504) {
      return 'Sem resposta: o componente está parado ou ainda a arrancar.';
    }
    const body = err.error as { message?: string; error?: string } | null;
    return body?.message ?? body?.error ?? `Erro ${err.status}`;
  }
  return err instanceof Error ? err.message : 'Erro desconhecido';
}
