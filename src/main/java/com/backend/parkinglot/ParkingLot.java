package com.backend.parkinglot;

import com.backend.parkinglot.entity.Gate;
import com.backend.parkinglot.entity.ParkingFee;
import com.backend.parkinglot.entity.ParkingFloor;
import com.backend.parkinglot.entity.ParkingReceipt;
import com.backend.parkinglot.entity.ParkingSpot;
import com.backend.parkinglot.entity.Ticket;
import com.backend.parkinglot.entity.Vehicle;
import com.backend.parkinglot.enums.GateType;
import com.backend.parkinglot.strategy.ParkingFeeStrategy;
import com.backend.parkinglot.strategy.ParkingStrategy;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Coordinates parking, active tickets, and checkout without serializing independent spots. */
public final class ParkingLot {
    private final List<ParkingFloor> floors;
    private final Map<String, Gate> gates;
    private final Clock clock;
    private final ParkingStrategy parkingStrategy;
    private final ParkingFeeStrategy feeStrategy;
    private final Map<String, Ticket> activeTickets = new ConcurrentHashMap<>();
    private final Map<VehicleKey, Boolean> parkedVehicles = new ConcurrentHashMap<>();

    private record VehicleKey(Vehicle vehicle) {
        @Override
        public boolean equals(Object other) {
            return other instanceof VehicleKey key && vehicle == key.vehicle;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(vehicle);
        }
    }

    /** Copies the floors and gates; duplicate gate IDs are rejected. Requires explicit selection and pricing policies. */
    public ParkingLot(List<ParkingFloor> floors, List<Gate> gates, Clock clock, ParkingStrategy parkingStrategy,
                      ParkingFeeStrategy feeStrategy) {
        this.floors = List.copyOf(floors);
        Map<String, Gate> registeredGates = new HashMap<>();
        for (Gate gate : gates) {
            if (registeredGates.putIfAbsent(gate.id(), gate) != null) {
                throw new IllegalArgumentException("duplicate gate id: " + gate.id());
            }
        }
        this.gates = Map.copyOf(registeredGates);
        this.clock = Objects.requireNonNull(clock, "clock");
        this.parkingStrategy = Objects.requireNonNull(parkingStrategy, "parkingStrategy");
        this.feeStrategy = Objects.requireNonNull(feeStrategy, "feeStrategy");
    }

    /** Reserves one vehicle object before spot selection; failed attempts release the reservation. */
    public Optional<Ticket> park(Vehicle vehicle, Gate gate) {
        requireGate(gate, GateType.ENTRY);
        Objects.requireNonNull(vehicle, "vehicle");
        VehicleKey vehicleKey = new VehicleKey(vehicle);
        if (parkedVehicles.putIfAbsent(vehicleKey, Boolean.TRUE) != null) {
            throw new IllegalStateException("vehicle already parked in this lot");
        }
        Optional<ParkingSpot> assigned = Optional.empty();
        boolean issued = false;
        try {
            String ticketId = UUID.randomUUID().toString();
            Instant entryTime = clock.instant();
            assigned = parkingStrategy.park(floors, vehicle);
            if (assigned.isEmpty()) {
                return Optional.empty();
            }
            Ticket ticket = new Ticket(ticketId, vehicle, assigned.get(), entryTime, gate.id());
            activeTickets.put(ticketId, ticket);
            issued = true;
            return Optional.of(ticket);
        } finally {
            if (!issued) {
                assigned.ifPresent(spot -> spot.removeVehicle(vehicle));
                parkedVehicles.remove(vehicleKey);
            }
        }
    }

    /** Prices outside the spot lock, then consumes the active ticket and frees its spot under that lock. */
    public ParkingReceipt unpark(Ticket ticket, Gate gate) {
        requireGate(gate, GateType.EXIT);
        Objects.requireNonNull(ticket, "ticket");
        if (activeTickets.get(ticket.getTicketId()) != ticket) {
            throw new IllegalArgumentException("ticket is not active in this lot");
        }
        Instant exitTime = clock.instant();
        if (exitTime.isBefore(ticket.getEntryTime())) {
            throw new IllegalArgumentException("exit time precedes entry time");
        }
        ParkingFee fee = Objects.requireNonNull(feeStrategy.calculate(ticket, exitTime), "fee");
        ParkingReceipt receipt = new ParkingReceipt(ticket, exitTime, fee, gate.id());
        return ticket.getSpot().withLock(() -> {
            if (activeTickets.get(ticket.getTicketId()) != ticket) {
                throw new IllegalArgumentException("ticket is not active in this lot");
            }
            if (!ticket.getSpot().removeVehicle(ticket.getVehicle())) {
                throw new IllegalStateException("ticket's vehicle no longer occupies spot " + ticket.getSpot().getSpotId());
            }
            activeTickets.remove(ticket.getTicketId());
            parkedVehicles.remove(new VehicleKey(ticket.getVehicle()));
            return receipt;
        });
    }

    private void requireGate(Gate gate, GateType type) {
        Objects.requireNonNull(gate, "gate");
        if (!gate.equals(gates.get(gate.id())) || gate.type() != type) {
            throw new IllegalArgumentException("gate " + gate.id() + " is not a registered " + type + " gate");
        }
    }

    /** Returns a non-reserving occupancy snapshot; spots may change immediately afterward. */
    public List<ParkingSpot> getAvailableSpots() {
        List<ParkingSpot> available = new ArrayList<>();
        for (ParkingFloor floor : floors) {
            for (ParkingSpot spot : floor.getSpots()) {
                if (!spot.isOccupied()) {
                    available.add(spot);
                }
            }
        }
        return List.copyOf(available);
    }

    /** Returns a non-reserving snapshot of free spots compatible with the vehicle. */
    public List<ParkingSpot> getAvailableSpots(Vehicle vehicle) {
        Objects.requireNonNull(vehicle, "vehicle");
        return getAvailableSpots().stream().filter(spot -> spot.canFitVehicle(vehicle)).toList();
    }
}
