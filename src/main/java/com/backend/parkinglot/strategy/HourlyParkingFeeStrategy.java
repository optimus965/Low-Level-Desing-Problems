package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.ParkingFee;
import com.backend.parkinglot.entity.Ticket;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Currency;
import java.util.Objects;

/** Charges a configured rate and currency per started hour; a zero-length stay costs zero. */
public final class HourlyParkingFeeStrategy implements ParkingFeeStrategy {
    private final BigDecimal hourlyRate;
    private final Currency currency;

    /** A negative rate is invalid; callers choose the rate and currency for their region. */
    public HourlyParkingFeeStrategy(BigDecimal hourlyRate, Currency currency) {
        this.hourlyRate = Objects.requireNonNull(hourlyRate, "hourlyRate");
        this.currency = Objects.requireNonNull(currency, "currency");
        if (hourlyRate.signum() < 0) {
            throw new IllegalArgumentException("hourlyRate must not be negative");
        }
    }

    @Override
    public ParkingFee calculate(Ticket ticket, Instant exitTime) {
        Objects.requireNonNull(ticket, "ticket");
        Objects.requireNonNull(exitTime, "exitTime");
        Duration duration = Duration.between(ticket.getEntryTime(), exitTime);
        if (duration.isNegative()) {
            throw new IllegalArgumentException("exit time precedes entry time");
        }
        long hours = duration.toHours();
        if (duration.compareTo(Duration.ofHours(hours)) > 0) {
            hours++;
        }
        return new ParkingFee(hourlyRate.multiply(BigDecimal.valueOf(hours)), currency);
    }
}
