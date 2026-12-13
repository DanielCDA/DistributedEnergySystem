package com.energia.coordinator;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Detecta eventos duplicados pelo eventId.
 * O Kafka entrega "pelo menos uma vez": o mesmo evento pode chegar repetido (reenvios do
 * produtor, ou reprocessamento depois de um reinicio). Guardar os ids ja vistos torna o
 * tratamento idempotente: processar duas vezes o mesmo evento tem o efeito de o processar uma.
 *
 * O id so e guardado DEPOIS de o evento ter sido processado (markProcessed). Assim, se o
 * processamento falhar a meio, o Kafka reentrega o evento e ele nao e confundido com um duplicado.
 * Os eventos do mesmo no tem a mesma chave, por isso chegam sempre a mesma particao, em ordem
 * e ao mesmo consumidor: nao ha corrida entre isProcessed e markProcessed.
 */
@Service
public class DeduplicationService {

    private static final long RETENTION_MILLIS = 60 * 60 * 1000L;

    private final ProcessedEventRepository repository;

    public DeduplicationService(ProcessedEventRepository repository) {
        this.repository = repository;
    }

    /** true se este evento ja foi processado (e duplicado). */
    public boolean isProcessed(String eventId) {
        return repository.existsById(eventId);
    }

    /** Regista que o evento ja foi processado. Chamar no fim do processamento. */
    public void markProcessed(String eventId) {
        repository.save(new ProcessedEvent(eventId, System.currentTimeMillis()));
    }

    /** Apaga os ids com mais de uma hora, para a tabela nao crescer sem limite. */
    @Scheduled(fixedRate = 600_000)
    @Transactional
    public void cleanup() {
        repository.deleteByProcessedAtMillisLessThan(System.currentTimeMillis() - RETENTION_MILLIS);
    }
}
