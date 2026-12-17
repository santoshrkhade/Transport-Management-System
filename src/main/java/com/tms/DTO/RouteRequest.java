package com.tms.DTO;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record RouteRequest(
        @NotBlank(message = "Origin is required")
        @Size(max = 100, message = "Origin must not exceed 100 characters")
        String origin,

        @NotBlank(message = "Destination is required")
        @Size(max = 100, message = "Destination must not exceed 100 characters")
        String destination,

        @DecimalMin(value = "0.0", inclusive = false, message = "Distance must be greater than 0")
        BigDecimal distanceKm,

        Boolean active
) {
}
