package com.backend.parkinglot;

import com.backend.parkinglot.entity.Car;
import com.backend.parkinglot.entity.Truck;
import com.backend.parkinglot.enums.SpotType;
import com.backend.testing.TestCase;
import com.backend.testing.TestType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParkingFloorTest {
    @Test
    @DisplayName("Assign compatible spots until the floor reaches capacity")
    @TestCase(
            description = "Select compatible spots and stop assigning when both spots are occupied",
            given = "A floor has one empty compact spot and one empty large spot",
            when = "A truck, a car, and then another car try to park in that order",
            then = "The truck takes the large spot, the first car takes the compact spot, and the second car gets no spot",
            type = TestType.BOUNDARY
    )
    void parksInFirstCompatibleAvailableSpot() {
        ParkingSpot compact = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingSpot large = new ParkingSpot("A-2", SpotType.LARGE);
        ParkingFloor floor = new ParkingFloor("A", List.of(compact, large));
        Truck truck = new Truck("T-1");

        assertSame(large, floor.tryPark(truck).orElseThrow());
        assertFalse(compact.isOccupied());
        assertSame(truck, large.getVehicle());
        assertSame(compact, floor.tryPark(new Car("C-1")).orElseThrow());
        assertTrue(floor.tryPark(new Car("C-2")).isEmpty());
    }

    @Test
    @DisplayName("Floor retains its spot list and rejects modification through the getter")
    @TestCase(
            description = "Keep the floor's spot membership independent of caller-owned lists",
            given = "A floor is created from a mutable list containing one spot",
            when = "The caller clears its list and attempts to clear the floor's spot list",
            then = "The floor still retains its ID and spot, and clearing its list throws UnsupportedOperationException",
            type = TestType.EXCEPTION
    )
    void keepsSpotCollectionFixed() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        List<ParkingSpot> source = new ArrayList<>(List.of(spot));
        ParkingFloor floor = new ParkingFloor("A", source);
        source.clear();

        assertEquals("A", floor.getFloorId());
        assertEquals(List.of(spot), floor.getSpots());
        assertThrows(UnsupportedOperationException.class, () -> floor.getSpots().clear());
    }

    @Test
    @DisplayName("Concurrent floor parking attempts cannot claim the same spot")
    @TestCase(
            description = "Prevent two vehicles from being assigned the floor's only spot",
            given = "A floor has one empty compact spot and two cars ready to park",
            when = "Both cars attempt to park concurrently",
            then = "Exactly one parking attempt succeeds and the spot is occupied",
            type = TestType.EDGE_CASE
    )
    void concurrentAttemptsCannotClaimSameSpot() throws Exception {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingFloor floor = new ParkingFloor("A", List.of(spot));
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<Optional<ParkingSpot>> first = workers.submit(() -> {
                start.await();
                return floor.tryPark(new Car("C-1"));
            });
            Future<Optional<ParkingSpot>> second = workers.submit(() -> {
                start.await();
                return floor.tryPark(new Car("C-2"));
            });

            start.countDown();
            long assigned = List.of(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS))
                    .stream().filter(Optional::isPresent).count();
            assertEquals(1, assigned);
            assertTrue(spot.isOccupied());
        } finally {
            workers.shutdownNow();
        }
    }
}
