package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.ParkingFloor;
import com.backend.parkinglot.entity.ParkingSpot;
import com.backend.parkinglot.entity.Vehicle;
import com.backend.parkinglot.enums.SpotType;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Prioritizes the smallest compatible spot, leaving larger spaces for vehicles that need them. */
public final class BestFitParkingStrategy implements ParkingStrategy {
    @Override
    public Optional<ParkingSpot> park(List<ParkingFloor> floors, Vehicle vehicle) {
        List<ParkingSpot> candidates = floors.stream()
                .flatMap(floor -> floor.getSpots().stream())
                .filter(spot -> spot.canFitVehicle(vehicle))
                .sorted(Comparator.comparingInt(spot -> preference(spot.getSpotType())))
                .toList();
        for (ParkingSpot spot : candidates) {
            if (spot.assignVehicle(vehicle)) {
                return Optional.of(spot);
            }
        }
        return Optional.empty();
    }

    private int preference(SpotType type) {
        return switch (type) {
            case BIKE -> 0;
            case COMPACT -> 1;
            case LARGE -> 2;
            case HANDICAPPED -> 3;
        };
    }
}
