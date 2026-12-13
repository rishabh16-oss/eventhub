package com.rishabh.eventhub.service;

import com.rishabh.eventhub.dto.BookingRequest;
import com.rishabh.eventhub.dto.BookingResponse;
import com.rishabh.eventhub.entity.*;
import com.rishabh.eventhub.exception.InvalidRequestException;
import com.rishabh.eventhub.exception.ResourceNotFoundException;
import com.rishabh.eventhub.repository.BookingRepository;
import com.rishabh.eventhub.repository.EventRepository;
import com.rishabh.eventhub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final UserRepository userRepository;

    @Transactional
    public BookingResponse book(String email, BookingRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Event event = eventRepository.findByIdForUpdate(request.eventId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Event not found with id " + request.eventId()));

        if (event.getStartTime().isBefore(LocalDateTime.now())) {
            throw new InvalidRequestException("This event has already started");
        }
        if (event.getAvailableSeats() < request.seats()) {
            throw new InvalidRequestException(
                    "Only " + event.getAvailableSeats() + " seats left");
        }

        event.setAvailableSeats(event.getAvailableSeats() - request.seats());
        eventRepository.save(event);

        Booking booking = Booking.builder()
                .user(user)
                .event(event)
                .seatsBooked(request.seats())
                .totalPrice(event.getPrice().multiply(BigDecimal.valueOf(request.seats())))
                .status(BookingStatus.CONFIRMED)
                .createdAt(LocalDateTime.now())
                .build();

        return toResponse(bookingRepository.save(booking));
    }

    @Transactional
    public BookingResponse cancel(String email, Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .filter(b -> b.getUser().getEmail().equals(email))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Booking not found with id " + bookingId));

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new InvalidRequestException("Booking is already cancelled");
        }

        Event event = eventRepository.findByIdForUpdate(booking.getEvent().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Event not found"));

        event.setAvailableSeats(event.getAvailableSeats() + booking.getSeatsBooked());
        eventRepository.save(event);

        booking.setStatus(BookingStatus.CANCELLED);
        return toResponse(bookingRepository.save(booking));
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> myBookings(String email) {
        return bookingRepository.findByUserEmailOrderByCreatedAtDesc(email).stream()
                .map(this::toResponse)
                .toList();
    }

    private BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getEvent().getId(), b.getEvent().getTitle(),
                b.getSeatsBooked(), b.getTotalPrice(), b.getStatus(), b.getCreatedAt());
    }
}