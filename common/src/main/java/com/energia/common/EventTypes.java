package com.energia.common;

/** Tipos de evento. Os 10 primeiros sao os sugeridos no enunciado. */
public final class EventTypes {

    public static final String PRODUCTION_UPDATED = "ENERGY_PRODUCTION_UPDATED";
    public static final String CONSUMPTION_UPDATED = "ENERGY_CONSUMPTION_UPDATED";
    public static final String SURPLUS_DETECTED = "ENERGY_SURPLUS_DETECTED";
    public static final String DEFICIT_DETECTED = "ENERGY_DEFICIT_DETECTED";
    public static final String REQUEST_CREATED = "ENERGY_REQUEST_CREATED";
    public static final String OFFER_CREATED = "ENERGY_OFFER_CREATED";
    public static final String ALLOCATION_PROPOSED = "ENERGY_ALLOCATION_PROPOSED";
    public static final String ALLOCATION_CONFIRMED = "ENERGY_ALLOCATION_CONFIRMED";
    public static final String STORAGE_UPDATED = "ENERGY_STORAGE_UPDATED";
    public static final String NODE_UNAVAILABLE = "ENERGY_NODE_UNAVAILABLE";

    // Extras: documentar no ficheiro de contratos
    public static final String NODE_STATE = "ENERGY_NODE_STATE";
    public static final String NODE_HEARTBEAT = "ENERGY_NODE_HEARTBEAT";
    public static final String NODE_RECOVERED = "ENERGY_NODE_RECOVERED";
    public static final String NODE_REMOVED = "ENERGY_NODE_REMOVED";
    public static final String CENTRAL_REQUEST = "ENERGY_CENTRAL_REQUEST";
    public static final String CENTRAL_RESPONSE = "ENERGY_CENTRAL_RESPONSE";

    private EventTypes() {
    }
}
