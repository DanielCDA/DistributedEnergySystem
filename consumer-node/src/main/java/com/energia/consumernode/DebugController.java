package com.energia.consumernode;

import com.energia.common.EventEnvelope;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Apoio aos testes: provoca duplicados e eventos atrasados de proposito. */
@RestController
@RequestMapping("/api/debug")
public class DebugController {

    private final NodePublisher publisher;

    public DebugController(NodePublisher publisher) {
        this.publisher = publisher;
    }

    @PostMapping("/duplicate")
    public EventEnvelope duplicate() {
        EventEnvelope event = publisher.resendLast();
        if (event == null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ainda nao foi publicado nenhum evento");
        }
        return event;
    }

    @PostMapping("/stale")
    public EventEnvelope stale() {
        return publisher.publishStale();
    }
}
