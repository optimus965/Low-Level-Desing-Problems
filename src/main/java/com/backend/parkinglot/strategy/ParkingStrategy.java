package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.ParkingFloor;
import com.backend.parkinglot.entity.ParkingSpot;
import com.backend.parkinglot.entity.Vehicle;

import java.util.List;
import java.util.Optional;

/** Selects and atomically claims one compatible spot, returning empty when none can be claimed. */
@FunctionalInterface
public interface ParkingStrategy {
    Optional<ParkingSpot> park(List<ParkingFloor> floors, Vehicle vehicle);
}
