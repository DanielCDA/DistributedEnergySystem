# Diagramas

Em Mermaid: o GitHub, o IntelliJ (plugin Mermaid) e https://mermaid.live mostram-nos como imagens.

## 1. Arquitectura

```mermaid
flowchart LR
    subgraph Nos["Consumer Nodes (o mesmo codigo, varias instancias)"]
        A["node-a<br/>REST + H2"]
        B["node-b<br/>REST + H2"]
        C["node-c<br/>REST + H2"]
    end

    K[("Kafka KRaft<br/>energy.telemetry<br/>energy.market<br/>energy.allocation<br/>energy.health<br/>energy.central")]

    subgraph Coord["Coordinator"]
        TL["Consumidores de telemetria x3"]
        GS["Estado global + deduplicacao"]
        AS["AllocationService + AllocationPolicy"]
        FD["FailureDetector"]
    end

    CEN["Production and Reserve Central"]
    UI["Kafka UI"]
    SPA["Interface Angular<br/>nginx + proxy"]

    A -- "telemetria, heartbeat, confirmacoes" --> K
    B --> K
    C --> K
    K -- "propostas de alocacao" --> A
    K --> B
    K --> C
    K -- "telemetria, heartbeat, confirmacoes" --> TL
    TL --> GS
    GS --> AS
    FD --> GS
    AS -- "propostas, eventos de mercado" --> K
    AS -- "pedidos de energia" --> K
    K -- "pedidos" --> CEN
    CEN -- "respostas" --> K
    UI -. "monitorizacao" .-> K
    SPA -- "REST /coordinator" --> Coord
    SPA -- "REST /central" --> CEN
    SPA -- "REST /nodes/id" --> A
    SPA -- "REST /nodes/id" --> B
    SPA -- "REST /nodes/id" --> C
```

## 2. Implantacao (Docker Compose)

```mermaid
flowchart TB
    subgraph Host["Computador (portas expostas)"]
        P1["localhost:9092 Kafka"]
        P2["localhost:8090 Kafka UI"]
        P6["localhost:4200 Interface Angular"]
        P3["localhost:8101 a 8104 nos"]
        P4["localhost:8200 Coordinator"]
        P5["localhost:8300 Central"]
    end

    subgraph Net["Rede Docker energia_default (Kafka em kafka:19092)"]
        kafka["kafka<br/>apache/kafka KRaft, 1 broker"]
        init["kafka-init<br/>cria os 5 topicos e termina"]
        ui["kafka-ui"]
        coord["coordinator :8200"]
        front["frontend nginx :80<br/>serve o Angular e faz proxy"]
        cen["central :8300"]
        na["node-a :8080"]
        nb["node-b :8080"]
        nc["node-c :8080"]
        nd["node-d :8080<br/>criado por scripts/novo-no"]
    end

    V1[("volume coordinator-data<br/>H2")]
    V2[("volumes node-x-data<br/>H2 de cada no")]

    init --> kafka
    ui --> kafka
    coord --> kafka
    cen --> kafka
    na --> kafka
    nb --> kafka
    nc --> kafka
    nd --> kafka
    coord --- V1
    na --- V2
    nb --- V2
    nc --- V2
    nd --- V2
    P1 --- kafka
    P2 --- ui
    P3 --- na
    P4 --- coord
    P5 --- cen
    P6 --- front
    front --- coord
    front --- cen
    front --- na
    front --- nb
    front --- nc
    front --- nd
```

## 3. Modelo de dominio

```mermaid
classDiagram
    class Device {
        id
        name
        type
        state
        powerKw
        priority
        usageStartHour
        usageEndHour
        dutyCycle
        productionType
        capacityKw
        capacityKwh
        storedKwh
        minReserveKwh
        chargeLimitKw
        dischargeLimitKw
    }
    class DeviceType {
        <<enumeration>>
        CONSUMPTION
        PRODUCTION
        STORAGE
    }
    class DeviceState {
        <<enumeration>>
        ACTIVE
        INACTIVE
        UNAVAILABLE
        SHED
    }
    class NodeSnapshot {
        nodeId
        nodePriority
        simHour
        productionKw
        consumptionKw
        shedKw
        netKw
    }
    class StorageInfo {
        storedKwh
        capacityKwh
        minReserveKwh
        maxChargeKw
        maxDischargeKw
    }
    class EventEnvelope {
        eventId
        eventType
        nodeId
        sequence
        occurredAt
        correlationId
        payload
    }
    class PlanProposal {
        planVersion
        nodeId
    }
    class AllocationItem {
        allocationId
        type
        fromNodeId
        toNodeId
        powerKw
    }
    class AllocationType {
        <<enumeration>>
        SURPLUS_TO_COORDINATOR
        COORDINATOR_SUPPLY
        CENTRAL_SUPPLY
        BATTERY_DISCHARGE
        BATTERY_CHARGE
        LOAD_SHEDDING
    }
    class PlanConfirmation {
        planVersion
        nodeId
        accepted
        reason
    }
    class Allocation {
        allocationId
        planVersion
        status
    }
    class NodeView {
        nodeId
        lastSequence
        lastSeenMillis
        status
    }
    class CentralRequest {
        requestId
        nodeId
        requestedKwh
    }
    class CentralGrant {
        requestId
        grantedKwh
        unmetKwh
        fromProductionKwh
        fromStorageKwh
    }

    Device --> DeviceType
    Device --> DeviceState
    NodeSnapshot "1" *-- "1" StorageInfo
    NodeSnapshot "1" o-- "*" Device : resume
    EventEnvelope ..> NodeSnapshot : payload de telemetria
    EventEnvelope ..> PlanProposal : payload de proposta
    PlanProposal "1" *-- "*" AllocationItem
    AllocationItem --> AllocationType
    EventEnvelope ..> PlanConfirmation : payload de confirmacao
    NodeView "1" o-- "1" NodeSnapshot : ultimo estado
    Allocation ..> AllocationItem : guarda para auditoria
    CentralRequest ..> CentralGrant : resposta
```

## 4. Sequencias

### 4.1 Novo dispositivo, excedente e alocacao (demos 2, 6 e 7)

```mermaid
sequenceDiagram
    actor U as Utilizador
    participant N as Consumer Node
    participant K as Kafka
    participant C as Coordinator
    participant M as Outro no

    U->>N: POST /api/devices (ar condicionado 1,5 kW)
    N->>N: guarda no H2 e recalcula o balanco
    N->>K: energy.telemetry (fotografia completa, chave nodeId)
    K->>C: entrega ao consumidor da particao
    C->>C: descarta duplicado ou atrasado, actualiza o estado global
    C->>K: energy.market (DEFICIT_DETECTED e REQUEST_CREATED)
    loop de 1 em 1 s
        C->>C: AllocationPolicy.plan e compara a impressao digital
    end
    C->>K: energy.allocation (ALLOCATION_PROPOSED, um por no)
    K->>N: proposta
    K->>M: proposta
    N->>N: valida contra o estado actual e aplica
    M->>M: valida contra o estado actual e aplica
    N->>K: ALLOCATION_CONFIRMED
    M->>K: ALLOCATION_CONFIRMED
    K->>C: confirmacoes
    C->>C: todos confirmaram, plano CONFIRMED
```

### 4.2 Pedido a central e energia nao satisfeita (demos 8 e 9)

```mermaid
sequenceDiagram
    participant C as Coordinator
    participant K as Kafka
    participant P as Central
    participant N as Consumer Node

    C->>C: policy.plan, sobra defice depois da reserva do Coordinator e das baterias
    C->>K: energy.central (CENTRAL_REQUEST, requestId com no, tick e valor)
    K->>P: pedido
    P->>P: aplica limite de fornecimento e reserva minima
    P->>K: CENTRAL_RESPONSE (concedido, nao satisfeito)
    K->>C: resposta
    C->>C: regista a concessao e volta a calcular o plano
    C->>K: ALLOCATION_PROPOSED (CENTRAL_SUPPLY e LOAD_SHEDDING)
    K->>N: proposta
    N->>N: corta os dispositivos de menor prioridade (SHED)
    N->>K: ALLOCATION_CONFIRMED
```

### 4.3 Duplicado e atrasado

```mermaid
sequenceDiagram
    participant N as Consumer Node
    participant K as Kafka
    participant C as Coordinator

    N->>K: evento E1 (eventId a, sequence 100)
    K->>C: E1
    C->>C: processa, sequence 100 e a mais recente
    N->>K: E1 outra vez (mesmo eventId a)
    K->>C: E1
    C->>C: eventId ja visto, ignora e conta como duplicado
    N->>K: evento E0 (eventId b, sequence 50)
    K->>C: E0
    C->>C: sequence 50 menor ou igual a 100, descarta e regista STALE_DISCARDED
```

### 4.4 Queda e recuperacao de um no (demo 10)

```mermaid
sequenceDiagram
    participant N as node-b
    participant K as Kafka
    participant C as Coordinator
    participant O as Outros nos

    N->>K: heartbeat de 2 em 2 s
    K->>C: heartbeats, atualiza o ultimo sinal
    Note over N: docker compose stop node-b
    C->>C: FailureDetector, mais de 6 s sem sinais
    C->>C: node-b passa a UNAVAILABLE, alocacoes do no CANCELLED
    C->>K: energy.health (NODE_UNAVAILABLE)
    C->>K: ALLOCATION_PROPOSED (plano novo sem node-b)
    K->>O: proposta
    O->>K: ALLOCATION_CONFIRMED
    Note over N: docker compose start node-b
    N->>K: telemetria (estado guardado no H2)
    K->>C: telemetria nova
    C->>C: RECOVERED, node-b volta a AVAILABLE
    C->>K: energy.health (NODE_RECOVERED)
    C->>K: ALLOCATION_PROPOSED (plano novo com node-b)
```
