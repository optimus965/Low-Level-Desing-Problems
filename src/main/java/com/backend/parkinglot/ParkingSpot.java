package com.backend.parkinglot;

import com.backend.parkinglot.entity.Bike;
import com.backend.parkinglot.entity.Vehicle;
import com.backend.parkinglot.enums.SpotType;
import com.backend.parkinglot.enums.VehicleType;

import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/** Represents one typed parking space with non-blocking assignment and removal attempts. */
public class ParkingSpot {
    private final String spotId;
    private final SpotType spotType;
    private volatile Vehicle vehicle;
    private volatile boolean isOccupied;  // volatile creates happens before relationship between read and subsequent read of the same variables by any thread

    private final ReentrantLock lock = new ReentrantLock();

    /** Runs a spot-specific state transition while assignment and removal are excluded. */
    <T> T withLock(Supplier<T> operation) {
        lock.lock();
        try {
            return operation.get();
        } finally {
            lock.unlock();
        }
    }

    public ParkingSpot(String spotId,SpotType spotType) {
        this.spotId = spotId;
        this.spotType = spotType;
        this.isOccupied = false;
    }
    /** Ignores occupancy: bikes fit all spots, cars fit non-bike spots, trucks fit only large; null throws {@link NullPointerException}. */
    public boolean canFitVehicle(Vehicle vehicle) {
        switch(vehicle.getVehicleType()) {
            case BIKE:
                return spotType == SpotType.BIKE || spotType == SpotType.COMPACT ||
                        spotType == SpotType.LARGE || spotType == SpotType.HANDICAPPED;
            case CAR:
                return spotType == SpotType.COMPACT || spotType == SpotType.LARGE ||
                        spotType == SpotType.HANDICAPPED;
            case TRUCK:
                return spotType == SpotType.LARGE;
            default:
                return false;
        }
    }
    /** Removes only the current occupant; waits for an in-progress assignment and returns false for another vehicle. */
    public boolean removeVehicle(Vehicle vehicle) {
        Objects.requireNonNull(vehicle, "vehicle");
        lock.lock();
        try {
            if (this.vehicle != vehicle) {
                return false;
            }
            this.vehicle = null;
            this.isOccupied = false;
            return true;
        } finally {
            lock.unlock();
        }
    }

    /** Attempts to assign a vehicle; returns false if occupied, incompatible, or locked; null may throw {@link NullPointerException}. */
    public boolean assignVehicle(Vehicle vehicle) {
        if(lock.tryLock()) {
            try {
                if(isOccupied || !canFitVehicle(vehicle)) {
                    return false;
                }
                this.vehicle = vehicle;
                this.isOccupied = true;
                return true;
            }
            finally {
                 lock.unlock();
            }
        }
        return false;
    }
    public String getSpotId() {
        return spotId;
    }
    public SpotType getSpotType() {
        return this.spotType;
    }
    /** Returns an occupancy snapshot that may change before the caller acts on it. */
    public boolean isOccupied() {
        return this.isOccupied;
    }

    /** Returns the vehicle reference without locking; it is not an atomic snapshot with {@link #isOccupied()}. */
    public Vehicle getVehicle() {
        return this.vehicle;
    }

}
