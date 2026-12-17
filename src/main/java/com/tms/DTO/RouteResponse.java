package com.tms.DTO;

import java.math.BigDecimal;
import java.time.Instant;

public record RouteResponse(
        Long routeId,
        String origin,
        String destination,
        BigDecimal distanceKm,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
}
