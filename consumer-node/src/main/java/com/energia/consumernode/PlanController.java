package com.energia.consumernode;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Mostra as ordens do Coordinator que estao em vigor neste no. */
@RestController
@RequestMapping("/api")
public class PlanController {

    private final NodeControl control;

    public PlanController(NodeControl control) {
        this.control = control;
    }

    @GetMapping("/plan")
    public NodeControl.PlanState plan() {
        return control.view();
    }
}
