package com.backend.parkinglot;

import com.backend.parkinglot.entity.Vehicle;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;

/** Groups a fixed set of spots and delegates concurrent assignment to each {@link ParkingSpot}. */
public class ParkingFloor {
    private static final Logger LOGGER = Logger.getLogger(ParkingFloor.class.getName());

    private final String floorId;
    private final List<ParkingSpot> spots;

    /** Copies the spots; a null or blank ID throws {@link IllegalArgumentException}, while null spots throw {@link NullPointerException}. */
    public ParkingFloor(String floorId, List<ParkingSpot> spots) {
        if (floorId == null || floorId.isBlank()) {
            throw new IllegalArgumentException("floorId must not be blank");
        }
        this.floorId = floorId;
        this.spots = List.copyOf(spots);
    }

    /** Tries spots in order; returns the assigned spot or empty if none accepts, including lock contention; null vehicles throw {@link NullPointerException}. */
    public Optional<ParkingSpot> tryPark(Vehicle vehicle) {
        Objects.requireNonNull(vehicle, "vehicle");
        for (ParkingSpot spot : spots) {
            // Checking availability first would race with another assignment; the spot decides atomically.
            if (spot.assignVehicle(vehicle)) {
                LOGGER.fine(() -> "Assigned spot " + spot.getSpotId() + " on floor " + floorId);
                return Optional.of(spot);
            }
        }
        LOGGER.fine(() -> "No spot could be assigned on floor " + floorId);
        return Optional.empty();
    }

    public String getFloorId() {
        return floorId;
    }

    /** Returns the unmodifiable spot list; individual {@link ParkingSpot} instances remain mutable. */
    public List<ParkingSpot> getSpots() {
        return spots;
    }
}
