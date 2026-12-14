package com.energia.coordinator;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Um TelemetryProcessor real, com o estado global real, mas sem base de dados nem Kafka:
 * a deduplicacao usa um conjunto em memoria e o registo e o publicador sao simulados.
 */
final class ProcessorFixture {

    final GlobalState state = new GlobalState();
    final DeduplicationService deduplication = mock(DeduplicationService.class);
    final OperationLogService operations = mock(OperationLogService.class);
    final CoordinatorPublisher publisher = mock(CoordinatorPublisher.class);
    final TelemetryProcessor processor;

    ProcessorFixture() {
        Set<String> seen = ConcurrentHashMap.newKeySet();
        when(deduplication.isProcessed(anyString())).thenAnswer(i -> seen.contains(i.<String>getArgument(0)));
        doAnswer(i -> {
            seen.add(i.getArgument(0));
            return null;
        }).when(deduplication).markProcessed(anyString());
        processor = new TelemetryProcessor(deduplication, state, operations, publisher);
    }
}
