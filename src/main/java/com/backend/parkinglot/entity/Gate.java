package com.backend.parkinglot.entity;

import com.backend.parkinglot.enums.GateType;

import java.util.Objects;

/** Identifies an entry or exit point of a parking lot; occupancy and tickets belong to the lot. */
public record Gate(String id, GateType type) {
    /** Requires a nonblank ID and a gate type. */
    public Gate {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("gate id must not be blank");
        }
        Objects.requireNonNull(type, "type");
    }
}
