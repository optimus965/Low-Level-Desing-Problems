package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.ParkingFee;
import com.backend.parkinglot.entity.Ticket;
import com.backend.parkinglot.enums.VehicleType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Currency;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Charges a separate hourly rate for each vehicle type in one configured currency. */
public final class VehicleTypeHourlyParkingFeeStrategy implements ParkingFeeStrategy {
    private final Map<VehicleType, HourlyParkingFeeStrategy> rates;

    /** Requires a nonnegative rate for every vehicle type; the currency may be chosen per region. */
    public VehicleTypeHourlyParkingFeeStrategy(Map<VehicleType, BigDecimal> hourlyRates, Currency currency) {
        Objects.requireNonNull(hourlyRates, "hourlyRates");
        Objects.requireNonNull(currency, "currency");
        EnumMap<VehicleType, HourlyParkingFeeStrategy> configured = new EnumMap<>(VehicleType.class);
        for (VehicleType type : VehicleType.values()) {
            configured.put(type, new HourlyParkingFeeStrategy(
                    Objects.requireNonNull(hourlyRates.get(type), "missing rate for " + type), currency));
        }
        this.rates = Map.copyOf(configured);
    }

    @Override
    public ParkingFee calculate(Ticket ticket, Instant exitTime) {
        Objects.requireNonNull(ticket, "ticket");
        return rates.get(ticket.getVehicle().getVehicleType()).calculate(ticket, exitTime);
    }
}
