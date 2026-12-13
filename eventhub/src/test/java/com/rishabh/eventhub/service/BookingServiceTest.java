package com.rishabh.eventhub.service;

import com.rishabh.eventhub.dto.BookingRequest;
import com.rishabh.eventhub.dto.BookingResponse;
import com.rishabh.eventhub.entity.*;
import com.rishabh.eventhub.exception.InvalidRequestException;
import com.rishabh.eventhub.exception.ResourceNotFoundException;
import com.rishabh.eventhub.repository.BookingRepository;
import com.rishabh.eventhub.repository.EventRepository;
import com.rishabh.eventhub.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final String EMAIL = "rahul@example.com";

    @Mock private BookingRepository bookingRepository;
    @Mock private EventRepository eventRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private BookingService bookingService;

    private User user;
    private Event event;

    @BeforeEach
    void setUp() {
        user = User.builder().id(1L).name("Rahul").email(EMAIL)
                .password("hash").role(Role.USER).build();

        event = Event.builder().id(10L).title("Tech Meetup")
                .startTime(LocalDateTime.now().plusDays(5))
                .capacity(5).availableSeats(5)
                .price(new BigDecimal("100.00")).build();
    }

    // ---------- book ----------

    @Test
    void book_success_reducesSeatsAndConfirmsBooking() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(bookingRepository.save(any(Booking.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        BookingResponse response = bookingService.book(EMAIL, new BookingRequest(10L, 2));

        assertThat(event.getAvailableSeats()).isEqualTo(3);
        assertThat(response.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(response.seatsBooked()).isEqualTo(2);
        assertThat(response.totalPrice()).isEqualByComparingTo("200.00");
        verify(eventRepository).save(event);
    }

    @Test
    void book_notEnoughSeats_throwsAndSavesNothing() {
        event.setAvailableSeats(1);
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> bookingService.book(EMAIL, new BookingRequest(10L, 3)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("seats left");

        assertThat(event.getAvailableSeats()).isEqualTo(1);
        verify(eventRepository, never()).save(any());
        verify(bookingRepository, never()).save(any());
    }

    @Test
    void book_eventNotFound_throws() {
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(eventRepository.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> bookingService.book(EMAIL, new BookingRequest(99L, 1)))
                .isInstanceOf(ResourceNotFoundException.class);

        verify(bookingRepository, never()).save(any());
    }

    @Test
    void book_eventAlreadyStarted_throws() {
        event.setStartTime(LocalDateTime.now().minusHours(1));
        when(userRepository.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> bookingService.book(EMAIL, new BookingRequest(10L, 1)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("already started");

        verify(bookingRepository, never()).save(any());
    }

    // ---------- cancel ----------

    @Test
    void cancel_success_restoresSeats() {
        event.setAvailableSeats(3);
        Booking booking = Booking.builder().id(1L).user(user).event(event)
                .seatsBooked(2).status(BookingStatus.CONFIRMED)
                .totalPrice(new BigDecimal("200.00")).createdAt(LocalDateTime.now()).build();

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));
        when(eventRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(event));
        when(bookingRepository.save(any(Booking.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        BookingResponse response = bookingService.cancel(EMAIL, 1L);

        assertThat(event.getAvailableSeats()).isEqualTo(5);
        assertThat(response.status()).isEqualTo(BookingStatus.CANCELLED);
    }

    @Test
    void cancel_someoneElsesBooking_throwsNotFound() {
        User other = User.builder().id(2L).email("other@example.com")
                .name("Other").password("hash").role(Role.USER).build();
        Booking booking = Booking.builder().id(1L).user(other).event(event)
                .seatsBooked(2).status(BookingStatus.CONFIRMED).build();

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancel(EMAIL, 1L))
                .isInstanceOf(ResourceNotFoundException.class);

        verifyNoInteractions(eventRepository);
    }

    @Test
    void cancel_alreadyCancelled_throws() {
        Booking booking = Booking.builder().id(1L).user(user).event(event)
                .seatsBooked(2).status(BookingStatus.CANCELLED).build();

        when(bookingRepository.findById(1L)).thenReturn(Optional.of(booking));

        assertThatThrownBy(() -> bookingService.cancel(EMAIL, 1L))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("already cancelled");

        verify(bookingRepository, never()).save(any());
    }
}