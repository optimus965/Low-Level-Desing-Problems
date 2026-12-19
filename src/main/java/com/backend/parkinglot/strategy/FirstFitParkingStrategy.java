package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.ParkingFloor;
import com.backend.parkinglot.entity.ParkingSpot;
import com.backend.parkinglot.entity.Vehicle;

import java.util.List;
import java.util.Optional;

/** Claims the first compatible available spot in floor and spot order. */
public final class FirstFitParkingStrategy implements ParkingStrategy {
    @Override
    public Optional<ParkingSpot> park(List<ParkingFloor> floors, Vehicle vehicle) {
        for (ParkingFloor floor : floors) {
            Optional<ParkingSpot> spot = floor.tryPark(vehicle);
            if (spot.isPresent()) {
                return spot;
            }
        }
        return Optional.empty();
    }
}
