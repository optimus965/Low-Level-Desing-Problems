package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.Car;
import com.backend.parkinglot.entity.ParkingFloor;
import com.backend.parkinglot.entity.ParkingSpot;
import com.backend.parkinglot.entity.Truck;
import com.backend.parkinglot.enums.SpotType;
import com.backend.testing.TestCase;
import com.backend.testing.TestType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BestFitParkingStrategyTest {
    private final BestFitParkingStrategy strategy = new BestFitParkingStrategy();

    @Test
    @DisplayName("Best fit prefers a smaller compatible spot across floors")
    @TestCase(
            description = "Choose a narrower compatible spot even when a larger one appears first",
            given = "A large spot on the first floor and a compact spot on the second floor",
            when = "A car is parked using best fit",
            then = "It takes the compact spot and leaves the large spot available",
            type = TestType.POSITIVE
    )
    void selectsSmallestCompatibleSpotAcrossFloors() {
        ParkingSpot large = new ParkingSpot("A-1", SpotType.LARGE);
        ParkingSpot compact = new ParkingSpot("B-1", SpotType.COMPACT);
        Car car = new Car("C-1");

        ParkingSpot selected = strategy.park(List.of(
                new ParkingFloor("A", List.of(large)),
                new ParkingFloor("B", List.of(compact))), car).orElseThrow();

        assertSame(compact, selected);
        assertSame(car, compact.getVehicle());
        assertFalse(large.isOccupied());
    }

    @Test
    @DisplayName("Best fit skips an occupied candidate while preserving equal-size order")
    @TestCase(
            description = "Try available spots of the preferred size in their original order",
            given = "An occupied compact spot, two free compact spots, and an earlier large spot",
            when = "A car is parked using best fit",
            then = "It takes the first free compact spot without changing the other spots",
            type = TestType.EDGE_CASE
    )
    void skipsOccupiedCandidateAndKeepsEqualSizeOrder() {
        ParkingSpot large = new ParkingSpot("A-1", SpotType.LARGE);
        ParkingSpot occupied = new ParkingSpot("B-1", SpotType.COMPACT);
        ParkingSpot firstFree = new ParkingSpot("B-2", SpotType.COMPACT);
        ParkingSpot secondFree = new ParkingSpot("B-3", SpotType.COMPACT);
        Car occupant = new Car("C-1");
        Car car = new Car("C-2");
        assertTrue(occupied.assignVehicle(occupant));

        ParkingSpot selected = strategy.park(List.of(
                new ParkingFloor("A", List.of(large)),
                new ParkingFloor("B", List.of(occupied, firstFree, secondFree))), car).orElseThrow();

        assertSame(firstFree, selected);
        assertSame(occupant, occupied.getVehicle());
        assertSame(car, firstFree.getVehicle());
        assertFalse(secondFree.isOccupied());
        assertFalse(large.isOccupied());
    }

    @Test
    @DisplayName("Best fit falls back to a larger compatible spot")
    @TestCase(
            description = "Use the next compatible size when the preferred size cannot be claimed",
            given = "An occupied compact spot and a free large spot",
            when = "Another car is parked using best fit",
            then = "It takes the large spot and leaves the original occupant undisturbed",
            type = TestType.EDGE_CASE
    )
    void fallsBackToLargerSpot() {
        ParkingSpot compact = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingSpot large = new ParkingSpot("A-2", SpotType.LARGE);
        Car occupant = new Car("C-1");
        Car car = new Car("C-2");
        assertTrue(compact.assignVehicle(occupant));

        ParkingSpot selected = strategy.park(List.of(new ParkingFloor("A", List.of(large, compact))), car)
                .orElseThrow();

        assertSame(large, selected);
        assertSame(occupant, compact.getVehicle());
        assertSame(car, large.getVehicle());
    }

    @Test
    @DisplayName("Best fit returns empty when no spot can accept a truck")
    @TestCase(
            description = "Do not claim an incompatible spot when no large spot exists",
            given = "No floors or a floor with only bike and compact spots",
            when = "A truck is parked using best fit",
            then = "Both attempts return empty and leave the spots unoccupied",
            type = TestType.NEGATIVE
    )
    void returnsEmptyWithoutCompatibleSpot() {
        ParkingSpot bike = new ParkingSpot("A-1", SpotType.BIKE);
        ParkingSpot compact = new ParkingSpot("A-2", SpotType.COMPACT);
        Truck truck = new Truck("T-1");

        assertTrue(strategy.park(List.of(), truck).isEmpty());
        assertTrue(strategy.park(List.of(new ParkingFloor("A", List.of(bike, compact))), truck).isEmpty());
        assertFalse(bike.isOccupied());
        assertFalse(compact.isOccupied());
    }
}
