package com.backend.parkinglot.entity;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.Objects;

/** A nonnegative charge in its stated currency. */
public record ParkingFee(BigDecimal amount, Currency currency) {
    public ParkingFee {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be negative");
        }
    }
}
