/** Formatos devolvidos pelas APIs REST do Coordinator, da central e dos nós. */

export interface NodeState {
  nodeId: string;
  status: string;
  nodePriority: number;
  productionKw: number;
  consumptionKw: number;
  netKw: number;
  classification: string;
  surplusKw: number;
  deficitKw: number;
  storedKwh: number;
  capacityKwh: number;
  lastSeenMsAgo: number;
  deviceCount: number;
}

export interface NetworkState {
  totalSurplusKw: number;
  totalDeficitKw: number;
  networkNetKw: number;
  availableNodes: number;
  nodes: NodeState[];
  metrics: Record<string, number>;
}

export interface PlannedAllocation {
  type: string;
  fromNodeId: string;
  toNodeId: string;
  powerKw: number;
}

export interface PlanView {
  planVersion: number;
  status: string;
  participants: string[];
  confirmedBy: string[];
  allocations: PlannedAllocation[];
  residualKw: Record<string, number>;
  unmetKw: Record<string, number>;
}

export interface StoredAllocation extends PlannedAllocation {
  allocationId: string;
  planVersion: number;
  status: string;
  createdAt: string;
}

export interface OperationLog {
  id: number;
  createdAt: string;
  kind: string;
  nodeId: string;
  details: string;
}

export interface CentralState {
  tick: number;
  productionCapacityKw: number;
  productionKw: number;
  supplyLimitKw: number;
  grantedThisTickKwh: number;
  storedKwh: number;
  storageCapacityKwh: number;
  minReserveKwh: number;
  usableStorageKwh: number;
}

export type DeviceType = 'CONSUMPTION' | 'PRODUCTION' | 'STORAGE';
export type ProductionType = 'SOLAR' | 'WIND' | 'GENERATOR';

export interface Device {
  id: number;
  name: string;
  type: DeviceType;
  state: string;
  powerKw: number;
  priority: number;
  usageStartHour: number | null;
  usageEndHour: number | null;
  dutyCycle: number;
  productionType: ProductionType | null;
  capacityKw: number;
  capacityKwh: number;
  storedKwh: number;
  minReserveKwh: number;
  chargeLimitKw: number;
  dischargeLimitKw: number;
}

export interface DeviceInfo {
  id: number;
  name: string;
  type: string;
  state: string;
  effectiveKw: number;
  priority: number;
}

export interface NodeBalance {
  nodeId: string;
  nodePriority: number;
  simHour: number;
  productionKw: number;
  consumptionKw: number;
  shedKw: number;
  netKw: number;
  storage: {
    storedKwh: number;
    capacityKwh: number;
    minReserveKwh: number;
    maxChargeKw: number;
    maxDischargeKw: number;
  };
  devices: DeviceInfo[];
}

export interface AllocationItem {
  allocationId: string;
  type: string;
  fromNodeId: string;
  toNodeId: string;
  powerKw: number;
}

/** As ordens do Coordinator em vigor num nó. */
export interface NodePlan {
  planVersion: number;
  batterySetpointKw: number;
  shedKw: number;
  items: AllocationItem[];
}

/** Resultado de uma leitura periódica: ou há dados, ou há um erro legível. */
export interface Polled<T> {
  data?: T;
  error?: string;
}

export interface RemovedNode {
  nodeId: string;
  removedAtMillis: number;
}
