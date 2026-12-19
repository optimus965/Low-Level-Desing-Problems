package com.backend.parkinglot.entity;

import java.time.Instant;
import java.util.Objects;

/** Records a completed checkout, its exit gate, and its calculated charge. */
public record ParkingReceipt(Ticket ticket, Instant exitTime, ParkingFee fee, String exitGateId) {
    public ParkingReceipt {
        Objects.requireNonNull(ticket, "ticket");
        Objects.requireNonNull(exitTime, "exitTime");
        Objects.requireNonNull(fee, "fee");
        if (exitGateId == null || exitGateId.isBlank()) {
            throw new IllegalArgumentException("exitGateId must not be blank");
        }
    }
}
