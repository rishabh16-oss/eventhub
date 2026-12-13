package com.rishabh.eventhub.dto;

import jakarta.validation.constraints.*;

public record BookingRequest(
        @NotNull(message = "Event id is required")
        Long eventId,

        @Min(value = 1, message = "Book at least 1 seat")
        @Max(value = 10, message = "You can book at most 10 seats at once")
        int seats
) {}