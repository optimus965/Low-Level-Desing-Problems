package com.backend.parkinglot;

import com.backend.parkinglot.entity.Vehicle;

import java.time.Instant;
import java.util.Objects;

/** Records entry details without parking or checkout; referenced vehicle and spot remain mutable. */
public final class Ticket {
    private final String ticketId;
    private final Vehicle vehicle;
    private final ParkingSpot spot;
    private final Instant entryTime;
    private final String entryGateId;

    /** Stores the supplied details without parking; blank IDs throw {@link IllegalArgumentException}, missing details throw {@link NullPointerException}. */
    public Ticket(String ticketId, Vehicle vehicle, ParkingSpot spot, Instant entryTime, String entryGateId) {
        if (ticketId == null || ticketId.isBlank()) {
            throw new IllegalArgumentException("ticketId must not be blank");
        }
        if (entryGateId == null || entryGateId.isBlank()) {
            throw new IllegalArgumentException("entryGateId must not be blank");
        }
        this.ticketId = ticketId;
        this.vehicle = Objects.requireNonNull(vehicle, "vehicle");
        this.spot = Objects.requireNonNull(spot, "spot");
        this.entryTime = Objects.requireNonNull(entryTime, "entryTime");
        this.entryGateId = entryGateId;
    }

    public String getTicketId() {
        return ticketId;
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public ParkingSpot getSpot() {
        return spot;
    }

    public Instant getEntryTime() {
        return entryTime;
    }

    public String getEntryGateId() {
        return entryGateId;
    }
}
