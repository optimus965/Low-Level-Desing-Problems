package com.backend.parkinglot;

import com.backend.parkinglot.entity.Bike;
import com.backend.parkinglot.entity.Car;
import com.backend.parkinglot.entity.Gate;
import com.backend.parkinglot.entity.ParkingFee;
import com.backend.parkinglot.entity.ParkingFloor;
import com.backend.parkinglot.entity.ParkingReceipt;
import com.backend.parkinglot.entity.ParkingSpot;
import com.backend.parkinglot.entity.Ticket;
import com.backend.parkinglot.entity.Truck;
import com.backend.parkinglot.entity.Vehicle;
import com.backend.parkinglot.enums.GateType;
import com.backend.parkinglot.enums.SpotType;
import com.backend.parkinglot.strategy.BestFitParkingStrategy;
import com.backend.parkinglot.strategy.FirstFitParkingStrategy;
import com.backend.parkinglot.strategy.HourlyParkingFeeStrategy;
import com.backend.parkinglot.strategy.ParkingFeeStrategy;
import com.backend.parkinglot.strategy.ParkingStrategy;
import com.backend.testing.TestCase;
import com.backend.testing.TestType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ParkingLotTest {
    private static final Instant ENTRY_TIME = Instant.parse("2026-01-01T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(ENTRY_TIME, ZoneOffset.UTC);
    private static final Gate ENTRY_GATE = new Gate("IN-1", GateType.ENTRY);
    private static final Gate SECOND_ENTRY_GATE = new Gate("IN-2", GateType.ENTRY);
    private static final Gate EXIT_GATE = new Gate("OUT-1", GateType.EXIT);
    private static final Gate SECOND_EXIT_GATE = new Gate("OUT-2", GateType.EXIT);
    private static final List<Gate> GATES = List.of(ENTRY_GATE, SECOND_ENTRY_GATE, EXIT_GATE, SECOND_EXIT_GATE);
    private static final ParkingFeeStrategy FEE_STRATEGY =
            new HourlyParkingFeeStrategy(new BigDecimal("10.00"), Currency.getInstance("USD"));

    @Test
    @DisplayName("Parking lot finds a compatible floor and issues a ticket")
    @TestCase(
            description = "Issue a ticket only after a compatible spot accepts the vehicle",
            given = "A bike-only first floor and a second floor with two large spots",
            when = "A truck and then a car enter the lot",
            then = "Each gets a distinct ticket for an occupied large spot on the second floor at the configured time",
            type = TestType.POSITIVE
    )
    void parksAcrossFloorsAndIssuesTickets() {
        ParkingSpot bikeSpot = new ParkingSpot("A-1", SpotType.BIKE);
        ParkingSpot firstLargeSpot = new ParkingSpot("B-1", SpotType.LARGE);
        ParkingSpot secondLargeSpot = new ParkingSpot("B-2", SpotType.LARGE);
        ParkingLot lot = new ParkingLot(List.of(
                new ParkingFloor("A", List.of(bikeSpot)),
                new ParkingFloor("B", List.of(firstLargeSpot, secondLargeSpot))
        ), GATES, CLOCK, new FirstFitParkingStrategy(), FEE_STRATEGY);
        Truck truck = new Truck("T-1");
        Car car = new Car("C-1");

        Ticket truckTicket = lot.park(truck, ENTRY_GATE).orElseThrow();
        Ticket carTicket = lot.park(car, SECOND_ENTRY_GATE).orElseThrow();

        assertSame(truck, truckTicket.getVehicle());
        assertSame(firstLargeSpot, truckTicket.getSpot());
        assertSame(car, carTicket.getVehicle());
        assertSame(secondLargeSpot, carTicket.getSpot());
        assertEquals(ENTRY_TIME, truckTicket.getEntryTime());
        assertEquals(ENTRY_TIME, carTicket.getEntryTime());
        assertEquals(ENTRY_GATE.id(), truckTicket.getEntryGateId());
        assertEquals(SECOND_ENTRY_GATE.id(), carTicket.getEntryGateId());
        assertFalse(truckTicket.getTicketId().isBlank());
        assertNotEquals(truckTicket.getTicketId(), carTicket.getTicketId());
        assertFalse(bikeSpot.isOccupied());
        assertSame(truck, firstLargeSpot.getVehicle());
        assertSame(car, secondLargeSpot.getVehicle());
    }

    @Test
    @DisplayName("Parking lot returns no ticket when every spot is unavailable")
    @TestCase(
            description = "Do not issue a ticket when no spot can accept a vehicle",
            given = "The only compact spot is occupied by another car",
            when = "A second car tries to enter the lot",
            then = "No ticket is returned and the first car remains parked",
            type = TestType.NEGATIVE
    )
    void doesNotIssueTicketWhenFull() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Car parkedCar = new Car("C-1");
        assertTrue(spot.assignVehicle(parkedCar));
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);

        assertTrue(lot.park(new Car("C-2"), ENTRY_GATE).isEmpty());
        assertSame(parkedCar, spot.getVehicle());
    }

    @Test
    @DisplayName("Concurrent parking attempts issue only one ticket for a single spot")
    @TestCase(
            description = "Do not issue two tickets for one concurrently claimed spot",
            given = "Two cars are ready to park in a lot with one empty compact spot",
            when = "Their parking attempts start together",
            then = "Exactly one receives a ticket and that car occupies the spot",
            type = TestType.EDGE_CASE
    )
    void concurrentParkingIssuesOnlyOneTicketForOneSpot() throws Exception {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<Optional<Ticket>> first = workers.submit(() -> {
                ready.countDown();
                start.await();
                return lot.park(new Car("C-1"), ENTRY_GATE);
            });
            Future<Optional<Ticket>> second = workers.submit(() -> {
                ready.countDown();
                start.await();
                return lot.park(new Car("C-2"), SECOND_ENTRY_GATE);
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            List<Ticket> tickets = List.of(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS))
                    .stream().flatMap(Optional::stream).toList();
            assertEquals(1, tickets.size());
            assertSame(spot, tickets.getFirst().getSpot());
            assertSame(tickets.getFirst().getVehicle(), spot.getVehicle());
        } finally {
            start.countDown();
            workers.shutdownNow();
        }
    }

    @Test
    @DisplayName("Concurrent entries cannot reserve the same vehicle for different spots")
    @TestCase(
            description = "Reserve a vehicle by identity before selecting a spot",
            given = "Two spots and a first parking attempt paused during spot selection",
            when = "The same vehicle object tries to enter through another gate",
            then = "The second request is rejected and the first receives the only ticket",
            type = TestType.EDGE_CASE
    )
    void concurrentEntriesReserveVehicleBeforeSpotSelection() throws Exception {
        ParkingSpot firstSpot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingSpot secondSpot = new ParkingSpot("A-2", SpotType.COMPACT);
        CountDownLatch selecting = new CountDownLatch(1);
        CountDownLatch proceed = new CountDownLatch(1);
        ParkingStrategy strategy = (floors, vehicle) -> {
            selecting.countDown();
            try {
                if (!proceed.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("selection timed out");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ex);
            }
            return new FirstFitParkingStrategy().park(floors, vehicle);
        };
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(firstSpot, secondSpot))),
                GATES, CLOCK, strategy, FEE_STRATEGY);
        Car car = new Car("C-1");
        ExecutorService workers = Executors.newSingleThreadExecutor();
        try {
            Future<Optional<Ticket>> first = workers.submit(() -> lot.park(car, ENTRY_GATE));
            assertTrue(selecting.await(5, TimeUnit.SECONDS));
            assertThrows(IllegalStateException.class, () -> lot.park(car, SECOND_ENTRY_GATE));
            proceed.countDown();
            assertSame(firstSpot, first.get(5, TimeUnit.SECONDS).orElseThrow().getSpot());
            assertFalse(secondSpot.isOccupied());
        } finally {
            proceed.countDown();
            workers.shutdownNow();
        }
    }

    @Test
    @DisplayName("Failed parking releases the vehicle reservation")
    @TestCase(
            description = "Allow the same vehicle to retry when no spot was available",
            given = "The only spot is occupied by another car",
            when = "Parking fails, the spot is freed, and the same car retries",
            then = "The retry receives a ticket",
            type = TestType.EDGE_CASE
    )
    void failedParkingReleasesVehicleReservation() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Car occupant = new Car("C-1");
        assertTrue(spot.assignVehicle(occupant));
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        Car waiting = new Car("C-2");

        assertTrue(lot.park(waiting, ENTRY_GATE).isEmpty());
        assertTrue(spot.removeVehicle(occupant));
        assertSame(spot, lot.park(waiting, ENTRY_GATE).orElseThrow().getSpot());
    }

    @Test
    @DisplayName("Busy checkout at one spot does not block another spot")
    @TestCase(
            description = "Coordinate checkout using only its spot lock",
            given = "Two cars occupy separate spots and the first spot's lock is held",
            when = "Both cars try to check out",
            then = "The second spot completes checkout before the first spot is unlocked",
            type = TestType.EDGE_CASE
    )
    void checkoutOnAnotherSpotDoesNotWaitForBusySpot() throws Exception {
        ParkingSpot firstSpot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingSpot secondSpot = new ParkingSpot("A-2", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(firstSpot, secondSpot))),
                GATES, CLOCK, new FirstFitParkingStrategy(), FEE_STRATEGY);
        Ticket firstTicket = lot.park(new Car("C-1"), ENTRY_GATE).orElseThrow();
        Ticket secondTicket = lot.park(new Car("C-2"), ENTRY_GATE).orElseThrow();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch unlock = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(3);
        try {
            Future<?> holder = workers.submit(() -> firstSpot.withLock(() -> {
                locked.countDown();
                try {
                    if (!unlock.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("spot lock timed out");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                return null;
            }));
            assertTrue(locked.await(5, TimeUnit.SECONDS));
            Future<ParkingReceipt> blocked = workers.submit(() -> lot.unpark(firstTicket, EXIT_GATE));
            Future<ParkingReceipt> independent = workers.submit(() -> lot.unpark(secondTicket, SECOND_EXIT_GATE));

            assertSame(secondTicket, independent.get(5, TimeUnit.SECONDS).ticket());
            assertFalse(blocked.isDone());
            unlock.countDown();
            assertSame(firstTicket, blocked.get(5, TimeUnit.SECONDS).ticket());
            holder.get(5, TimeUnit.SECONDS);
        } finally {
            unlock.countDown();
            workers.shutdownNow();
        }
    }

    @Test
    @DisplayName("A busy spot does not stop parking at another spot")
    @TestCase(
            description = "Skip a contended spot and assign another available spot",
            given = "Two free spots with the first spot's lock held",
            when = "A car parks while the first spot is busy",
            then = "It takes the second spot and the first remains available afterward",
            type = TestType.EDGE_CASE
    )
    void parkingCanUseAnotherSpotWhileFirstIsLocked() throws Exception {
        ParkingSpot firstSpot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingSpot secondSpot = new ParkingSpot("A-2", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(firstSpot, secondSpot))),
                GATES, CLOCK, new FirstFitParkingStrategy(), FEE_STRATEGY);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch unlock = new CountDownLatch(1);
        ExecutorService workers = Executors.newSingleThreadExecutor();
        try {
            Future<?> holder = workers.submit(() -> firstSpot.withLock(() -> {
                locked.countDown();
                try {
                    if (!unlock.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("spot lock timed out");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(ex);
                }
                return null;
            }));
            assertTrue(locked.await(5, TimeUnit.SECONDS));

            assertSame(secondSpot, lot.park(new Car("C-1"), ENTRY_GATE).orElseThrow().getSpot());
            unlock.countDown();
            holder.get(5, TimeUnit.SECONDS);
            assertSame(firstSpot, lot.park(new Car("C-2"), ENTRY_GATE).orElseThrow().getSpot());
        } finally {
            unlock.countDown();
            workers.shutdownNow();
        }
    }

    @Test
    @DisplayName("Checkout keeps its spot and vehicle reserved until complete")
    @TestCase(
            description = "Do not issue another ticket during checkout's spot release and index cleanup",
            given = "Checkout is paused after releasing the vehicle while retaining the spot lock",
            when = "Another car and the original car both try to park",
            then = "Neither enters during checkout, and the original car can enter after it completes",
            type = TestType.EDGE_CASE
    )
    void parkingCannotRaceWithCheckoutOnTheSameSpot() throws Exception {
        CountDownLatch released = new CountDownLatch(1);
        CountDownLatch finish = new CountDownLatch(1);
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT) {
            @Override
            public boolean removeVehicle(Vehicle vehicle) {
                boolean removed = super.removeVehicle(vehicle);
                if (removed) {
                    released.countDown();
                    try {
                        if (!finish.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("checkout timed out");
                        }
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException(ex);
                    }
                }
                return removed;
            }
        };
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        Car original = new Car("C-1");
        Ticket ticket = lot.park(original, ENTRY_GATE).orElseThrow();
        ExecutorService workers = Executors.newSingleThreadExecutor();
        try {
            Future<ParkingReceipt> checkout = workers.submit(() -> lot.unpark(ticket, EXIT_GATE));
            assertTrue(released.await(5, TimeUnit.SECONDS));

            assertTrue(lot.park(new Car("C-2"), ENTRY_GATE).isEmpty());
            assertThrows(IllegalStateException.class, () -> lot.park(original, ENTRY_GATE));
            finish.countDown();
            assertSame(ticket, checkout.get(5, TimeUnit.SECONDS).ticket());
            assertSame(spot, lot.park(original, ENTRY_GATE).orElseThrow().getSpot());
        } finally {
            finish.countDown();
            workers.shutdownNow();
        }
    }

    @Test
    @DisplayName("A failed selection does not keep the vehicle reserved")
    @TestCase(
            description = "Release the reservation when spot selection throws before assignment",
            given = "A selection policy that fails once before trying any spot",
            when = "The same vehicle retries after the failure",
            then = "The retry parks successfully",
            type = TestType.EXCEPTION
    )
    void selectionFailureReleasesVehicleReservation() {
        AtomicInteger attempts = new AtomicInteger();
        ParkingStrategy strategy = (floors, vehicle) -> {
            if (attempts.getAndIncrement() == 0) {
                throw new IllegalStateException("selection unavailable");
            }
            return new FirstFitParkingStrategy().park(floors, vehicle);
        };
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                strategy, FEE_STRATEGY);
        Car car = new Car("C-1");

        assertThrows(IllegalStateException.class, () -> lot.park(car, ENTRY_GATE));
        assertSame(spot, lot.park(car, ENTRY_GATE).orElseThrow().getSpot());
    }

    @Test
    @DisplayName("Parking lot rejects a missing vehicle")
    @TestCase(
            description = "Require a vehicle before attempting to park",
            given = "A parking lot with no floors and a null vehicle",
            when = "Parking is attempted",
            then = "NullPointerException is thrown",
            type = TestType.EXCEPTION
    )
    void rejectsMissingVehicle() {
        ParkingLot lot = new ParkingLot(List.of(), GATES, CLOCK, new FirstFitParkingStrategy(), FEE_STRATEGY);

        assertThrows(NullPointerException.class, () -> lot.park(null, ENTRY_GATE));
    }

    @Test
    @DisplayName("Checkout charges for started hours and makes the spot reusable")
    @TestCase(
            description = "Unparking completes the active ticket and releases its spot after pricing",
            given = "A car parks at the start of an hour and exits 61 minutes later",
            when = "Its ticket is checked out and a second car parks",
            then = "The receipt records two billed hours and the same spot becomes reusable",
            type = TestType.POSITIVE
    )
    void checkoutCalculatesFeeAndReleasesSpot() {
        Clock clock = mock(Clock.class);
        Instant exitTime = ENTRY_TIME.plusSeconds(61 * 60);
        when(clock.instant()).thenReturn(ENTRY_TIME, exitTime, exitTime);
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, clock,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        Car car = new Car("C-1");
        Ticket ticket = lot.park(car, ENTRY_GATE).orElseThrow();

        ParkingReceipt receipt = lot.unpark(ticket, EXIT_GATE);

        assertSame(ticket, receipt.ticket());
        assertEquals(ENTRY_GATE.id(), ticket.getEntryGateId());
        assertEquals(EXIT_GATE.id(), receipt.exitGateId());
        assertEquals(exitTime, receipt.exitTime());
        assertEquals(new BigDecimal("20.00"), receipt.fee().amount());
        assertEquals(Currency.getInstance("USD"), receipt.fee().currency());
        assertFalse(spot.isOccupied());
        assertNull(spot.getVehicle());
        assertSame(spot, lot.park(new Car("C-2"), ENTRY_GATE).orElseThrow().getSpot());
    }

    @Test
    @DisplayName("Invalid and reused tickets cannot release an occupied spot")
    @TestCase(
            description = "Only the issued active ticket is accepted for checkout",
            given = "A car has an active ticket for the lot's only spot",
            when = "A forged ticket, a foreign ticket, and a reused ticket are checked out",
            then = "Invalid tickets are rejected without changing occupancy and a valid checkout works once",
            type = TestType.NEGATIVE
    )
    void rejectsForeignForgedAndReusedTickets() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        Car car = new Car("C-1");
        Ticket ticket = lot.park(car, ENTRY_GATE).orElseThrow();
        Ticket forged = new Ticket(ticket.getTicketId(), car, spot, ENTRY_TIME, ENTRY_GATE.id());
        Ticket foreign = new Ticket("other-lot", car, spot, ENTRY_TIME, ENTRY_GATE.id());

        assertThrows(IllegalArgumentException.class, () -> lot.unpark(forged, EXIT_GATE));
        assertThrows(IllegalArgumentException.class, () -> lot.unpark(foreign, EXIT_GATE));
        assertSame(car, spot.getVehicle());
        lot.unpark(ticket, EXIT_GATE);
        assertThrows(IllegalArgumentException.class, () -> lot.unpark(ticket, EXIT_GATE));
    }

    @Test
    @DisplayName("A pricing failure leaves the active vehicle parked")
    @TestCase(
            description = "Do not free the spot or consume a ticket when fee calculation fails",
            given = "A parked car and a fee strategy that throws on checkout",
            when = "Checkout is attempted",
            then = "The error propagates and the car remains parked with its active ticket",
            type = TestType.EXCEPTION
    )
    void pricingFailurePreservesParkingState() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Car car = new Car("C-1");
        ParkingFeeStrategy failing = (ticket, time) -> { throw new IllegalStateException("pricing unavailable"); };
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), failing);
        Ticket ticket = lot.park(car, ENTRY_GATE).orElseThrow();

        assertThrows(IllegalStateException.class, () -> lot.unpark(ticket, EXIT_GATE));
        assertSame(car, spot.getVehicle());
        assertThrows(IllegalStateException.class, () -> lot.park(car, ENTRY_GATE));
    }

    @Test
    @DisplayName("Availability lists only free compatible spots and is not a reservation")
    @TestCase(
            description = "Observe current free spots without changing their occupancy",
            given = "A bike spot and a compact spot, with the compact spot initially free",
            when = "Availability is read before and after a car parks",
            then = "The snapshots reflect occupancy and compatibility without reserving spots",
            type = TestType.EDGE_CASE
    )
    void reportsAvailableSpotsByVehicle() {
        ParkingSpot bikeSpot = new ParkingSpot("A-1", SpotType.BIKE);
        ParkingSpot compact = new ParkingSpot("A-2", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(bikeSpot, compact))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        List<ParkingSpot> before = lot.getAvailableSpots();

        assertEquals(List.of(bikeSpot, compact), before);
        assertEquals(List.of(compact), lot.getAvailableSpots(new Car("C-2")));
        assertThrows(UnsupportedOperationException.class, () -> before.clear());
        assertTrue(lot.getAvailableSpots(new Truck("T-2")).isEmpty());
        lot.park(new Car("C-1"), ENTRY_GATE).orElseThrow();
        assertEquals(List.of(bikeSpot, compact), before);
        assertEquals(List.of(bikeSpot), lot.getAvailableSpots());
        assertEquals(List.of(bikeSpot), lot.getAvailableSpots(new Bike("B-1")));
        assertTrue(lot.getAvailableSpots(new Car("C-2")).isEmpty());
    }

    @Test
    @DisplayName("Best-fit strategy preserves the large spot for a truck")
    @TestCase(
            description = "Prefer narrower compatible spaces before larger spaces",
            given = "A large spot appears before a compact spot",
            when = "A car then a truck park under the best-fit policy",
            then = "The car takes compact and the truck takes large",
            type = TestType.POSITIVE
    )
    void bestFitUsesSmallerCompatibleSpot() {
        ParkingSpot large = new ParkingSpot("A-1", SpotType.LARGE);
        ParkingSpot compact = new ParkingSpot("A-2", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(large, compact))), GATES, CLOCK,
                new BestFitParkingStrategy(), FEE_STRATEGY);

        assertSame(compact, lot.park(new Car("C-1"), ENTRY_GATE).orElseThrow().getSpot());
        assertSame(large, lot.park(new Truck("T-1"), ENTRY_GATE).orElseThrow().getSpot());
    }

    @Test
    @DisplayName("One vehicle object cannot receive two active tickets")
    @TestCase(
            description = "Prevent duplicate active sessions for the same vehicle instance",
            given = "A car is already parked with one of two available spots",
            when = "The same car object attempts to park again",
            then = "The request fails and the other spot stays free",
            type = TestType.NEGATIVE
    )
    void preventsDuplicateActiveVehicle() {
        ParkingSpot first = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingSpot second = new ParkingSpot("A-2", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(first, second))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        Car car = new Car("C-1");
        lot.park(car, ENTRY_GATE).orElseThrow();

        assertThrows(IllegalStateException.class, () -> lot.park(car, ENTRY_GATE));
        assertEquals(List.of(second), lot.getAvailableSpots());
    }

    @Test
    @DisplayName("Distinct vehicle objects remain independent even when equal")
    @TestCase(
            description = "Use object identity rather than vehicle equality for parking reservations",
            given = "Two distinct cars whose equals and hashCode consider them equal",
            when = "Both cars park in different spots",
            then = "Each receives its own ticket and occupies a different spot",
            type = TestType.EDGE_CASE
    )
    void vehicleReservationsUseIdentity() {
        ParkingSpot firstSpot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingSpot secondSpot = new ParkingSpot("A-2", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(firstSpot, secondSpot))),
                GATES, CLOCK, new FirstFitParkingStrategy(), FEE_STRATEGY);
        Car first = new Car("C-1") {
            @Override
            public boolean equals(Object other) {
                return other instanceof Car;
            }

            @Override
            public int hashCode() {
                return 1;
            }
        };
        Car second = new Car("C-2") {
            @Override
            public boolean equals(Object other) {
                return other instanceof Car;
            }

            @Override
            public int hashCode() {
                return 1;
            }
        };

        assertSame(firstSpot, lot.park(first, ENTRY_GATE).orElseThrow().getSpot());
        assertSame(secondSpot, lot.park(second, ENTRY_GATE).orElseThrow().getSpot());
    }

    @Test
    @DisplayName("Concurrent checkouts cannot use one ticket twice")
    @TestCase(
            description = "A ticket is consumed atomically by the lot",
            given = "Two checkouts are waiting for the same active ticket",
            when = "Both attempt to unpark at the same time",
            then = "Only one succeeds and the spot is empty",
            type = TestType.EDGE_CASE
    )
    void concurrentCheckoutUsesTicketOnlyOnce() throws Exception {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        Ticket ticket = lot.park(new Car("C-1"), ENTRY_GATE).orElseThrow();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = workers.submit(() -> checkoutOnce(lot, ticket, EXIT_GATE, ready, start));
            Future<Boolean> second = workers.submit(() -> checkoutOnce(lot, ticket, SECOND_EXIT_GATE, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertNotEquals(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS));
            assertFalse(spot.isOccupied());
        } finally {
            start.countDown();
            workers.shutdownNow();
        }
    }

    @Test
    @DisplayName("Competing checkouts may price twice but consume one ticket")
    @TestCase(
            description = "Recheck the active ticket under its spot lock after pricing",
            given = "Two checkout requests paused inside fee calculation for the same ticket",
            when = "Both calculations finish and checkout resumes",
            then = "Both calculations run but only one checkout succeeds and releases the spot",
            type = TestType.EDGE_CASE
    )
    void competingCheckoutsRevalidateAfterPricing() throws Exception {
        CountDownLatch calculating = new CountDownLatch(2);
        CountDownLatch finishPricing = new CountDownLatch(1);
        AtomicInteger calculations = new AtomicInteger();
        ParkingFeeStrategy pricing = (ticket, time) -> {
            calculations.incrementAndGet();
            calculating.countDown();
            try {
                if (!finishPricing.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("pricing timed out");
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(ex);
            }
            return FEE_STRATEGY.calculate(ticket, time);
        };
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), pricing);
        Ticket ticket = lot.park(new Car("C-1"), ENTRY_GATE).orElseThrow();
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService workers = Executors.newFixedThreadPool(2);
        try {
            Future<Boolean> first = workers.submit(() -> checkoutOnce(lot, ticket, EXIT_GATE, ready, start));
            Future<Boolean> second = workers.submit(() -> checkoutOnce(lot, ticket, SECOND_EXIT_GATE, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            assertTrue(calculating.await(5, TimeUnit.SECONDS));
            finishPricing.countDown();

            assertNotEquals(first.get(5, TimeUnit.SECONDS), second.get(5, TimeUnit.SECONDS));
            assertEquals(2, calculations.get());
            assertFalse(spot.isOccupied());
            assertThrows(IllegalArgumentException.class, () -> lot.unpark(ticket, EXIT_GATE));
        } finally {
            start.countDown();
            finishPricing.countDown();
            workers.shutdownNow();
        }
    }

    private boolean checkoutOnce(ParkingLot lot, Ticket ticket, Gate gate, CountDownLatch ready,
                                 CountDownLatch start) throws InterruptedException {
        ready.countDown();
        start.await();
        try {
            lot.unpark(ticket, gate);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    @Test
    @DisplayName("Unregistered and wrong-direction gates cannot park or check out")
    @TestCase(
            description = "Only registered gates with the required direction may start or end a session",
            given = "A lot with two entry and two exit gates and one free spot",
            when = "An unregistered gate or the wrong type is used for entry or checkout",
            then = "No spot or ticket is changed and valid gates can still complete the session",
            type = TestType.NEGATIVE
    )
    void rejectsInvalidGateWithoutChangingSession() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        Gate foreign = new Gate("IN-3", GateType.ENTRY);
        Gate conflicting = new Gate(ENTRY_GATE.id(), GateType.EXIT);
        Car car = new Car("C-1");

        assertThrows(IllegalArgumentException.class, () -> lot.park(car, foreign));
        assertThrows(IllegalArgumentException.class, () -> lot.park(car, EXIT_GATE));
        assertThrows(IllegalArgumentException.class, () -> lot.park(car, conflicting));
        assertThrows(NullPointerException.class, () -> lot.park(car, null));
        assertFalse(spot.isOccupied());

        Ticket ticket = lot.park(car, SECOND_ENTRY_GATE).orElseThrow();
        assertThrows(IllegalArgumentException.class, () -> lot.unpark(ticket, ENTRY_GATE));
        assertThrows(IllegalArgumentException.class, () -> lot.unpark(ticket, foreign));
        assertThrows(NullPointerException.class, () -> lot.unpark(ticket, null));
        assertSame(car, spot.getVehicle());
        ParkingReceipt receipt = lot.unpark(ticket, SECOND_EXIT_GATE);
        assertEquals(SECOND_ENTRY_GATE.id(), ticket.getEntryGateId());
        assertEquals(SECOND_EXIT_GATE.id(), receipt.exitGateId());
        assertFalse(spot.isOccupied());
    }

    @Test
    @DisplayName("Lot rejects duplicate gate identifiers")
    @TestCase(
            description = "Prevent ambiguous gate registration",
            given = "Two gates with the same ID but different directions",
            when = "The lot is created",
            then = "Construction rejects the duplicate ID",
            type = TestType.EXCEPTION
    )
    void rejectsDuplicateGateIds() {
        assertThrows(IllegalArgumentException.class, () -> new ParkingLot(List.of(),
                List.of(ENTRY_GATE, new Gate(ENTRY_GATE.id(), GateType.EXIT)), CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY));
    }

    @Test
    @DisplayName("Gate and receipt require identifiers and gate direction")
    @TestCase(
            description = "Reject incomplete gate configuration and checkout records",
            given = "A gate or receipt with a missing identifier or gate type",
            when = "The value is created",
            then = "Invalid gate IDs, gate types, and exit gate IDs are rejected",
            type = TestType.EXCEPTION
    )
    void rejectsInvalidGateAndReceiptDetails() {
        assertThrows(IllegalArgumentException.class, () -> new Gate(" ", GateType.ENTRY));
        assertThrows(NullPointerException.class, () -> new Gate("IN-1", null));
        Ticket ticket = new Ticket("T-1", new Car("C-1"),
                new ParkingSpot("A-1", SpotType.COMPACT), ENTRY_TIME, ENTRY_GATE.id());
        ParkingFee fee = FEE_STRATEGY.calculate(ticket, ENTRY_TIME);
        assertThrows(IllegalArgumentException.class,
                () -> new ParkingReceipt(ticket, ENTRY_TIME, fee, " "));
    }

    @Test
    @DisplayName("Checkout refuses to clear a spot taken by another vehicle")
    @TestCase(
            description = "Keep a replacement occupant when the ticket no longer matches the spot",
            given = "A car has a ticket but its spot is externally released and assigned to another car",
            when = "The stale ticket is checked out",
            then = "Checkout fails and leaves the replacement car parked",
            type = TestType.NEGATIVE
    )
    void checkoutDoesNotRemoveAnotherOccupant() {
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        ParkingLot lot = new ParkingLot(List.of(new ParkingFloor("A", List.of(spot))), GATES, CLOCK,
                new FirstFitParkingStrategy(), FEE_STRATEGY);
        Car first = new Car("C-1");
        Ticket ticket = lot.park(first, ENTRY_GATE).orElseThrow();
        assertTrue(spot.removeVehicle(first));
        Car replacement = new Car("C-2");
        assertTrue(spot.assignVehicle(replacement));

        assertThrows(IllegalStateException.class, () -> lot.unpark(ticket, EXIT_GATE));
        assertSame(replacement, spot.getVehicle());
    }
}
