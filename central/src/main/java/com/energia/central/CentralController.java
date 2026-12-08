package com.energia.central;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class CentralController {

    private final CentralState state;

    public CentralController(CentralState state) {
        this.state = state;
    }

    @GetMapping("/state")
    public Map<String, Object> state() {
        return state.view();
    }
}
