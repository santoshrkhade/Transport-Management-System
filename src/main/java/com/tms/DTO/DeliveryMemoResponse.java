package com.tms.DTO;

import com.tms.Entity.MemoStatus;

import java.time.Instant;
import java.time.LocalDate;

public record DeliveryMemoResponse(
        Long memoId,
        LocalDate memoDate,
        String driverName,
        String vehicleId,
        Long routeId,
        String origin,
        String destination,
        MemoStatus status,
        LocalDate departureDate,
        LocalDate arrivalDate,
        long lrCount,
        Instant createdAt,
        Instant updatedAt
) {
}
