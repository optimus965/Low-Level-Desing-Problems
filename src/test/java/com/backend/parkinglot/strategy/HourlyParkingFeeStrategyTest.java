package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.Bike;
import com.backend.parkinglot.entity.Car;
import com.backend.parkinglot.entity.ParkingFee;
import com.backend.parkinglot.entity.ParkingSpot;
import com.backend.parkinglot.entity.Ticket;
import com.backend.parkinglot.enums.SpotType;
import com.backend.parkinglot.enums.VehicleType;
import com.backend.testing.TestCase;
import com.backend.testing.TestType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class HourlyParkingFeeStrategyTest {
    private static final Instant ENTRY = Instant.parse("2026-01-01T10:00:00Z");
    private static final Ticket TICKET = new Ticket("T-1", new Car("C-1"),
            new ParkingSpot("A-1", SpotType.COMPACT), ENTRY, "IN-1");

    @Test
    @DisplayName("Hourly fee rounds up partial hours in the configured currency")
    @TestCase(
            description = "Bill each started hour at the region's configured rate",
            given = "A 12.50 EUR hourly rate and a ticket at 10:00",
            when = "Fees are calculated at 10:00, 11:00, and 11:00:01",
            then = "The amounts are zero, one hourly rate, and two hourly rates in EUR",
            type = TestType.BOUNDARY
    )
    void billsStartedHours() {
        HourlyParkingFeeStrategy strategy = new HourlyParkingFeeStrategy(
                new BigDecimal("12.50"), Currency.getInstance("EUR"));

        assertEquals(new BigDecimal("0.00"), strategy.calculate(TICKET, ENTRY).amount());
        assertEquals(new BigDecimal("12.50"), strategy.calculate(TICKET, ENTRY.plusSeconds(3600)).amount());
        ParkingFee fee = strategy.calculate(TICKET, ENTRY.plusSeconds(3601));
        assertEquals(new BigDecimal("25.00"), fee.amount());
        assertEquals(Currency.getInstance("EUR"), fee.currency());
    }

    @Test
    @DisplayName("Hourly fee rejects a reversed stay and negative rates")
    @TestCase(
            description = "Reject invalid pricing configuration or a stay ending before entry",
            given = "A ticket at 10:00 and an hourly pricing policy",
            when = "A negative rate is configured or the exit time is 09:59",
            then = "IllegalArgumentException is thrown",
            type = TestType.EXCEPTION
    )
    void rejectsInvalidPricingInputs() {
        assertThrows(IllegalArgumentException.class, () -> new HourlyParkingFeeStrategy(
                new BigDecimal("-1"), Currency.getInstance("EUR")));
        HourlyParkingFeeStrategy strategy = new HourlyParkingFeeStrategy(
                BigDecimal.ONE, Currency.getInstance("EUR"));
        assertThrows(IllegalArgumentException.class,
                () -> strategy.calculate(TICKET, ENTRY.minusSeconds(60)));
    }

    @Test
    @DisplayName("Vehicle-type pricing applies distinct rates in the configured region")
    @TestCase(
            description = "Choose an hourly rate from the ticket's vehicle type",
            given = "A region priced in INR with different bike, car, and truck rates",
            when = "Bike and car tickets for one hour are priced",
            then = "Each receives its type's configured charge in INR",
            type = TestType.POSITIVE
    )
    void pricesByVehicleType() {
        VehicleTypeHourlyParkingFeeStrategy strategy = new VehicleTypeHourlyParkingFeeStrategy(
                Map.of(VehicleType.BIKE, new BigDecimal("5.00"),
                        VehicleType.CAR, new BigDecimal("10.00"),
                        VehicleType.TRUCK, new BigDecimal("20.00")), Currency.getInstance("INR"));
        Ticket bikeTicket = new Ticket("T-2", new Bike("B-1"),
                new ParkingSpot("A-2", SpotType.BIKE), ENTRY, "IN-1");

        assertEquals(new ParkingFee(new BigDecimal("5.00"), Currency.getInstance("INR")),
                strategy.calculate(bikeTicket, ENTRY.plusSeconds(3600)));
        assertEquals(new ParkingFee(new BigDecimal("10.00"), Currency.getInstance("INR")),
                strategy.calculate(TICKET, ENTRY.plusSeconds(3600)));
        assertThrows(NullPointerException.class, () -> new VehicleTypeHourlyParkingFeeStrategy(
                Map.of(VehicleType.CAR, BigDecimal.ONE), Currency.getInstance("INR")));
    }
}
