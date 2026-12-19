package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.Car;
import com.backend.parkinglot.entity.ParkingFloor;
import com.backend.parkinglot.entity.ParkingSpot;
import com.backend.parkinglot.enums.SpotType;
import com.backend.testing.TestCase;
import com.backend.testing.TestType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FirstFitParkingStrategyTest {
    private final FirstFitParkingStrategy strategy = new FirstFitParkingStrategy();

    @Test
    @DisplayName("First fit takes the first compatible spot in floor and spot order")
    @TestCase(
            description = "Select by traversal order rather than by spot size",
            given = "A bike-only spot followed by a large spot, with a compact spot later",
            when = "A car is parked using first fit",
            then = "The car takes the earlier large spot and leaves the compact spot free",
            type = TestType.POSITIVE
    )
    void selectsFirstCompatibleSpotInFloorOrder() {
        ParkingSpot bike = new ParkingSpot("A-1", SpotType.BIKE);
        ParkingSpot large = new ParkingSpot("A-2", SpotType.LARGE);
        ParkingSpot compact = new ParkingSpot("B-1", SpotType.COMPACT);
        Car car = new Car("C-1");

        ParkingSpot selected = strategy.park(List.of(
                new ParkingFloor("A", List.of(bike, large)),
                new ParkingFloor("B", List.of(compact))), car).orElseThrow();

        assertSame(large, selected);
        assertSame(car, large.getVehicle());
        assertFalse(bike.isOccupied());
        assertFalse(compact.isOccupied());
    }

    @Test
    @DisplayName("First fit skips occupied spots and continues to later floors")
    @TestCase(
            description = "Continue searching when an earlier compatible spot cannot be claimed",
            given = "The first floor's compact spot is occupied and the second floor has a free one",
            when = "Another car is parked using first fit",
            then = "It takes the second floor's spot without replacing the first occupant",
            type = TestType.EDGE_CASE
    )
    void skipsOccupiedSpot() {
        ParkingSpot occupied = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingSpot available = new ParkingSpot("B-1", SpotType.COMPACT);
        Car first = new Car("C-1");
        Car second = new Car("C-2");
        assertTrue(occupied.assignVehicle(first));

        ParkingSpot selected = strategy.park(List.of(
                new ParkingFloor("A", List.of(occupied)),
                new ParkingFloor("B", List.of(available))), second).orElseThrow();

        assertSame(available, selected);
        assertSame(first, occupied.getVehicle());
        assertSame(second, available.getVehicle());
    }

    @Test
    @DisplayName("First fit returns empty when no spot can accept the car")
    @TestCase(
            description = "Do not assign a vehicle when there is no compatible available spot",
            given = "No floors or only a bike-only spot",
            when = "A car is parked using first fit",
            then = "Both attempts return empty and the bike-only spot remains free",
            type = TestType.NEGATIVE
    )
    void returnsEmptyWithoutCompatibleSpot() {
        ParkingSpot bike = new ParkingSpot("A-1", SpotType.BIKE);
        Car car = new Car("C-1");

        assertTrue(strategy.park(List.of(), car).isEmpty());
        assertTrue(strategy.park(List.of(new ParkingFloor("A", List.of(bike))), car).isEmpty());
        assertFalse(bike.isOccupied());
    }
}
