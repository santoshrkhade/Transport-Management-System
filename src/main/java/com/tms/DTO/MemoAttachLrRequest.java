package com.tms.DTO;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record MemoAttachLrRequest(
        @NotEmpty(message = "At least one LR ID is required")
        List<Long> lrIds
) {
}
