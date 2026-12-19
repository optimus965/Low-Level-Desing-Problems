package com.backend.parkinglot;

import com.backend.parkinglot.entity.Bike;
import com.backend.parkinglot.entity.Car;
import com.backend.parkinglot.entity.Truck;
import com.backend.parkinglot.entity.Vehicle;
import com.backend.parkinglot.enums.SpotType;
import com.backend.testing.TestCase;
import com.backend.testing.TestType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParkingSpotTest {

    @Test
    @DisplayName("New parking spot starts empty and retains its details")
    @TestCase(
            description = "A newly created spot has its configured identity and no occupant",
            given = "A compact spot with ID A-1 is created",
            when = "Its identity and occupancy are inspected",
            then = "Its ID and type match the configuration, and it is unoccupied with no vehicle",
            type = TestType.POSITIVE
    )
    void newSpotIsEmptyAndRetainsItsDetails() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);

        assertEquals("A-1", spot.getSpotId());
        assertEquals(SpotType.COMPACT, spot.getSpotType());
        assertFalse(spot.isOccupied());
        assertNull(spot.getVehicle());
    }

    @ParameterizedTest
    @MethodSource("vehicleAndSpotCombinations")
    @DisplayName("Vehicle compatibility determines whether a spot can be assigned")
    @TestCase(
            description = "Accept compatible vehicle and spot combinations and reject incompatible ones",
            given = "An empty spot and a vehicle from the compatibility matrix",
            when = "Compatibility is checked and assignment is attempted",
            then = "Both results match the expected fit; a compatible vehicle occupies the spot, otherwise it stays empty",
            type = TestType.EDGE_CASE
    )
    void checksVehicleCompatibility(Vehicle vehicle, SpotType spotType, boolean expectedFit) {
        ParkingSpot spot = new ParkingSpot("A-1", spotType);

        assertEquals(expectedFit, spot.canFitVehicle(vehicle));
        assertEquals(expectedFit, spot.assignVehicle(vehicle));
        assertEquals(expectedFit, spot.isOccupied());
        if (expectedFit) {
            assertSame(vehicle, spot.getVehicle());
        } else {
            assertNull(spot.getVehicle());
        }
    }

    static Stream<Arguments> vehicleAndSpotCombinations() {
        return Stream.of(
                Arguments.of(new Bike("B-1"), SpotType.BIKE, true),
                Arguments.of(new Bike("B-1"), SpotType.COMPACT, true),
                Arguments.of(new Bike("B-1"), SpotType.LARGE, true),
                Arguments.of(new Bike("B-1"), SpotType.HANDICAPPED, true),
                Arguments.of(new Car("C-1"), SpotType.BIKE, false),
                Arguments.of(new Car("C-1"), SpotType.COMPACT, true),
                Arguments.of(new Car("C-1"), SpotType.LARGE, true),
                Arguments.of(new Car("C-1"), SpotType.HANDICAPPED, true),
                Arguments.of(new Truck("T-1"), SpotType.BIKE, false),
                Arguments.of(new Truck("T-1"), SpotType.COMPACT, false),
                Arguments.of(new Truck("T-1"), SpotType.LARGE, true),
                Arguments.of(new Truck("T-1"), SpotType.HANDICAPPED, false)
        );
    }

    @Test
    @DisplayName("Occupied spot rejects another car without replacing its occupant")
    @TestCase(
            description = "Prevent a second vehicle from taking an occupied spot",
            given = "A compact spot already holds the first car",
            when = "A second car attempts to park in the same spot",
            then = "The attempt fails and the first car remains the occupant",
            type = TestType.NEGATIVE
    )
    void occupiedSpotRejectsAnotherVehicleWithoutReplacingFirst() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Car firstCar = new Car("C-1");
        Car secondCar = new Car("C-2");

        assertTrue(spot.assignVehicle(firstCar));
        assertFalse(spot.assignVehicle(secondCar));
        assertTrue(spot.isOccupied());
        assertSame(firstCar, spot.getVehicle());
    }

    @Test
    @DisplayName("Concurrent parking attempts assign only one car to a spot")
    @TestCase(
            description = "Ensure competing assignments cannot claim the same spot twice",
            given = "Eight cars are ready to claim one empty compact spot",
            when = "All assignment attempts start together",
            then = "Exactly one succeeds and the spot contains the winning car",
            type = TestType.EDGE_CASE
    )
    void concurrentAssignmentsAllowOnlyOneVehicle() throws Exception {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        int contenders = 8;
        CountDownLatch ready = new CountDownLatch(contenders);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(contenders);
        List<Car> cars = new ArrayList<>();
        List<Future<Boolean>> results = new ArrayList<>();

        try {
            for (int i = 0; i < contenders; i++) {
                Car car = new Car("C-" + i);
                cars.add(car);
                results.add(workers.submit(() -> {
                    ready.countDown();
                    start.await();
                    return spot.assignVehicle(car);
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            int successes = 0;
            Car winner = null;
            for (int i = 0; i < contenders; i++) {
                if (results.get(i).get(5, TimeUnit.SECONDS)) {
                    successes++;
                    winner = cars.get(i);
                }
            }
            assertEquals(1, successes);
            assertTrue(spot.isOccupied());
            assertSame(winner, spot.getVehicle());
        } finally {
            start.countDown();
            workers.shutdownNow();
        }
    }

    @Test
    @DisplayName("Removing a car frees its spot for a bike")
    @TestCase(
            description = "A vacated spot can be assigned to another compatible vehicle",
            given = "A compact spot contains a car",
            when = "The car is removed and a bike attempts to park",
            then = "The spot becomes empty before accepting the bike as its new occupant",
            type = TestType.POSITIVE
    )
    void removingVehicleFreesSpotForAnotherVehicle() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Car firstCar = new Car("C-1");
        Bike bike = new Bike("B-1");

        assertTrue(spot.assignVehicle(firstCar));
        assertTrue(spot.removeVehicle(firstCar));

        assertFalse(spot.isOccupied());
        assertNull(spot.getVehicle());
        assertTrue(spot.assignVehicle(bike));
        assertSame(bike, spot.getVehicle());
    }

    @Test
    @DisplayName("Removing a different vehicle does not free an occupied spot")
    @TestCase(
            description = "Only the currently assigned vehicle can release a spot",
            given = "A compact spot occupied by one car",
            when = "Another car is removed",
            then = "Removal fails and the original occupant remains",
            type = TestType.NEGATIVE
    )
    void removalChecksOccupant() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Car parked = new Car("C-1");
        assertTrue(spot.assignVehicle(parked));

        assertFalse(spot.removeVehicle(new Car("C-2")));
        assertTrue(spot.isOccupied());
        assertSame(parked, spot.getVehicle());
        assertTrue(spot.removeVehicle(parked));
        assertFalse(spot.removeVehicle(parked));
    }
}
