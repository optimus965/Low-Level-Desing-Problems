package com.backend.parkinglot;

import com.backend.parkinglot.entity.Car;
import com.backend.parkinglot.enums.SpotType;
import com.backend.testing.TestCase;
import com.backend.testing.TestType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TicketTest {
    @Test
    @DisplayName("Ticket retains issued details without changing the spot")
    @TestCase(
            description = "Record the entry details without assigning a parking spot",
            given = "A car, an empty compact spot, an issued ID, and an entry time",
            when = "A ticket is created",
            then = "The ticket retains the details and the spot remains empty",
            type = TestType.POSITIVE
    )
    void storesEntryDetailsWithoutAssigningSpot() {
        Car car = new Car("C-1");
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Instant entryTime = Instant.parse("2026-01-01T10:00:00Z");

        Ticket ticket = new Ticket("T-1", car, spot, entryTime, "IN-1");

        assertEquals("T-1", ticket.getTicketId());
        assertSame(car, ticket.getVehicle());
        assertSame(spot, ticket.getSpot());
        assertEquals(entryTime, ticket.getEntryTime());
        assertEquals("IN-1", ticket.getEntryGateId());
        assertFalse(spot.isOccupied());
    }

    @Test
    @DisplayName("Ticket rejects missing or blank identifiers")
    @TestCase(
            description = "Require a nonblank ID for every issued ticket",
            given = "Valid parking details but a null or blank ticket ID",
            when = "A ticket is created",
            then = "IllegalArgumentException is thrown",
            type = TestType.EXCEPTION
    )
    void rejectsMissingOrBlankTicketId() {
        Car car = new Car("C-1");
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Instant entryTime = Instant.parse("2026-01-01T10:00:00Z");

        assertThrows(IllegalArgumentException.class, () -> new Ticket(null, car, spot, entryTime, "IN-1"));
        assertThrows(IllegalArgumentException.class, () -> new Ticket(" ", car, spot, entryTime, "IN-1"));
    }

    @Test
    @DisplayName("Ticket rejects missing vehicle, spot, or entry time")
    @TestCase(
            description = "Require all parking details when recording entry",
            given = "A valid ticket ID and one missing parking detail at a time",
            when = "A ticket is created",
            then = "NullPointerException is thrown for the missing vehicle, spot, or entry time",
            type = TestType.EXCEPTION
    )
    void rejectsMissingParkingDetails() {
        Car car = new Car("C-1");
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Instant entryTime = Instant.parse("2026-01-01T10:00:00Z");

        assertThrows(NullPointerException.class, () -> new Ticket("T-1", null, spot, entryTime, "IN-1"));
        assertThrows(NullPointerException.class, () -> new Ticket("T-1", car, null, entryTime, "IN-1"));
        assertThrows(NullPointerException.class, () -> new Ticket("T-1", car, spot, null, "IN-1"));
    }

    @Test
    @DisplayName("Ticket rejects a blank entry gate ID")
    @TestCase(
            description = "Require an entry gate identifier for a ticket",
            given = "Valid vehicle and spot details but no entry gate ID",
            when = "A ticket is created",
            then = "IllegalArgumentException is thrown",
            type = TestType.EXCEPTION
    )
    void rejectsMissingEntryGateId() {
        Car car = new Car("C-1");
        ParkingSpot spot = new ParkingSpot("A-1", SpotType.COMPACT);
        Instant entryTime = Instant.parse("2026-01-01T10:00:00Z");

        assertThrows(IllegalArgumentException.class, () -> new Ticket("T-1", car, spot, entryTime, null));
        assertThrows(IllegalArgumentException.class, () -> new Ticket("T-1", car, spot, entryTime, " "));
    }
}
