package com.energia.consumernode;

import com.energia.common.AllocationItem;
import com.energia.common.AllocationType;
import com.energia.common.NodeSnapshot;
import com.energia.common.PlanConfirmation;
import com.energia.common.PlanProposal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import java.util.List;

/**
 * O "painel de controlo" do no: guarda as ordens do Coordinator em vigor e valida as propostas novas.
 *
 * Uma proposta e aceite se o no a consegue cumprir com o estado que tem agora (por exemplo, se tem mesmo
 * o excedente que o Coordinator lhe pede para entregar). Se for aceite, passa a
 * valer: a bateria segue o novo ponto de operacao (setpoint) e o corte de consumo e aplicado.
 * Uma proposta com versao igual ou mais antiga que a em vigor e um duplicado ou chegou atrasada.
 */
@Component
public class NodeControl {

    private static final Logger log = LoggerFactory.getLogger(NodeControl.class);
    private static final double TOLERANCE_KW = 0.05;

    public record PlanState(long planVersion, double batterySetpointKw, double shedKw, List<AllocationItem> items) {
    }

    private final BalanceService balanceService;
    private final LoadShedder loadShedder;

    private long planVersion = 0;
    private double batterySetpointKw = 0;   // positivo: a carregar; negativo: a descarregar
    private double shedKw = 0;
    private List<AllocationItem> items = List.of();

    public NodeControl(BalanceService balanceService, LoadShedder loadShedder) {
        this.balanceService = balanceService;
        this.loadShedder = loadShedder;
    }

    /** Devolve a confirmacao a enviar ao Coordinator, ou null se a proposta deve ser ignorada. */
    public synchronized PlanConfirmation apply(PlanProposal proposal) {
        String nodeId = proposal.nodeId();

        if (proposal.planVersion() < planVersion) {
            return null; // atrasada: ja temos um plano mais recente
        }
        if (proposal.planVersion() == planVersion) {
            return new PlanConfirmation(planVersion, nodeId, true, "ja aplicado"); // duplicado: confirma de novo
        }

        double charge = sum(proposal.items(), AllocationType.BATTERY_CHARGE);
        double discharge = sum(proposal.items(), AllocationType.BATTERY_DISCHARGE);
        double shed = sum(proposal.items(), AllocationType.LOAD_SHEDDING);
        double toCoordinator = sum(proposal.items(), AllocationType.SURPLUS_TO_COORDINATOR);

        NodeSnapshot snapshot = balanceService.snapshot();
        if (discharge > snapshot.storage().maxDischargeKw() + TOLERANCE_KW) {
            return reject(proposal, "a bateria nao consegue descarregar " + discharge
                    + " kW (maximo " + snapshot.storage().maxDischargeKw() + " kW)");
        }
        if (charge > snapshot.storage().maxChargeKw() + TOLERANCE_KW) {
            return reject(proposal, "a bateria nao consegue carregar " + charge
                    + " kW (maximo " + snapshot.storage().maxChargeKw() + " kW)");
        }
        if (toCoordinator > Math.max(snapshot.netKw(), 0) + TOLERANCE_KW) {
            return reject(proposal, "o Coordinator pede " + toCoordinator
                    + " kW de excedente, mas o no so tem " + Math.max(snapshot.netKw(), 0) + " kW");
        }
        if (shed > snapshot.consumptionKw() + TOLERANCE_KW) {
            return reject(proposal, "nao ha " + shed + " kW de consumo para cortar");
        }

        planVersion = proposal.planVersion();
        batterySetpointKw = charge - discharge;
        shedKw = shed;
        items = List.copyOf(proposal.items());
        loadShedder.apply(shedKw);

        log.info("Plano {} aceite: bateria {} kW, corte {} kW, {} alocacoes",
                planVersion, batterySetpointKw, shedKw, items.size());
        return new PlanConfirmation(planVersion, nodeId, true, "ok");
    }

    public synchronized double batterySetpointKw() {
        return batterySetpointKw;
    }

    public synchronized PlanState view() {
        return new PlanState(planVersion, batterySetpointKw, shedKw, items);
    }

    private PlanConfirmation reject(PlanProposal proposal, String reason) {
        log.warn("Plano {} recusado: {}", proposal.planVersion(), reason);
        return new PlanConfirmation(proposal.planVersion(), proposal.nodeId(), false, reason);
    }

    private static double sum(List<AllocationItem> items, AllocationType type) {
        return items.stream()
                .filter(i -> i.type() == type)
                .mapToDouble(AllocationItem::powerKw)
                .sum();
    }
}
