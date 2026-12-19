package com.backend.parkinglot.entity;

import com.backend.parkinglot.enums.VehicleType;

public class Car extends Vehicle {

    public Car(String licensePlate) {
        super(licensePlate,VehicleType.CAR);
    }
}
