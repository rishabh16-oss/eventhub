package com.rishabh.eventhub.dto;

import com.rishabh.eventhub.entity.BookingStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BookingResponse(
        Long id,
        Long eventId,
        String eventTitle,
        int seatsBooked,
        BigDecimal totalPrice,
        BookingStatus status,
        LocalDateTime createdAt
) {}