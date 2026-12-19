package com.backend.parkinglot.entity;

import com.backend.parkinglot.enums.VehicleType;

/** Base parking vehicle with a fixed type and a license plate stored without validation. */
public abstract class Vehicle {
    private final String licensePlate;
    private final VehicleType vehicleType;
    public Vehicle(String licensePlate,VehicleType vehicleType) {
        this.licensePlate = licensePlate;
        this.vehicleType = vehicleType;
    }
    public String getLicensePlate() {
        return this.licensePlate;
    }
    public VehicleType getVehicleType() {
        return this.vehicleType;
    }
}
