package com.energia.coordinator;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Detecta eventos duplicados pelo eventId.
 * O Kafka entrega "pelo menos uma vez": o mesmo evento pode chegar repetido (reenvios do
 * produtor, ou reprocessamento depois de um reinicio). Guardar os ids ja vistos torna o
 * tratamento idempotente: processar duas vezes o mesmo evento tem o efeito de o processar uma.
 */
@Service
public class DeduplicationService {

    private static final long RETENTION_MILLIS = 60 * 60 * 1000L;

    private final ProcessedEventRepository repository;

    public DeduplicationService(ProcessedEventRepository repository) {
        this.repository = repository;
    }

    /** Devolve true se e a primeira vez que vemos este evento; false se e duplicado. */
    public synchronized boolean markProcessed(String eventId) {
        if (repository.existsById(eventId)) {
            return false;
        }
        repository.save(new ProcessedEvent(eventId, System.currentTimeMillis()));
        return true;
    }

    /** Apaga os ids com mais de uma hora, para a tabela nao crescer sem limite. */
    @Scheduled(fixedRate = 600_000)
    @Transactional
    public void cleanup() {
        repository.deleteByProcessedAtMillisLessThan(System.currentTimeMillis() - RETENTION_MILLIS);
    }
}
