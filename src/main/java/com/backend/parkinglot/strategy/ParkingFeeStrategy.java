package com.backend.parkinglot.strategy;

import com.backend.parkinglot.entity.ParkingFee;
import com.backend.parkinglot.entity.Ticket;

import java.time.Instant;

/** Computes a fee without external side effects; concurrent checkout attempts may calculate before only one succeeds. */
@FunctionalInterface
public interface ParkingFeeStrategy {
    ParkingFee calculate(Ticket ticket, Instant exitTime);
}
