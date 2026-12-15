package com.rishabh.eventhub.service;

import com.rishabh.eventhub.dto.EventRequest;
import com.rishabh.eventhub.dto.EventResponse;
import com.rishabh.eventhub.entity.Event;
import com.rishabh.eventhub.entity.Role;
import com.rishabh.eventhub.entity.User;
import com.rishabh.eventhub.exception.ForbiddenException;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EventServiceTest {

    private static final String OWNER = "owner@example.com";
    private static final String OTHER = "other@example.com";
    private static final String ADMIN = "admin@eventhub.com";

    @Mock private EventRepository eventRepository;
    @Mock private UserRepository userRepository;
    @Mock private BookingRepository bookingRepository;
    @InjectMocks private EventService eventService;

    private User owner;

    @BeforeEach
    void setUp() {
        owner = User.builder().id(5L).name("Owner").email(OWNER)
                .password("hash").role(Role.ORGANIZER).build();
    }

    private EventRequest request(int capacity) {
        return new EventRequest("Updated title", "desc", "Indore Hub",
                LocalDateTime.now().plusDays(10), capacity, new BigDecimal("150.00"));
    }

    private Event eventWith(int capacity, int available) {
        return Event.builder().id(1L).title("Old title").venue("Old venue")
                .startTime(LocalDateTime.now().plusDays(5))
                .capacity(capacity).availableSeats(available)
                .price(BigDecimal.TEN).organizer(owner).build();
    }

    // ---------- create / read ----------

    @Test
    void create_setsOrganizerAndFullAvailability() {
        when(userRepository.findByEmail(OWNER)).thenReturn(Optional.of(owner));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        EventResponse response = eventService.create(OWNER, request(20));

        assertThat(response.availableSeats()).isEqualTo(20);
        assertThat(response.organizerId()).isEqualTo(5L);
    }

    @Test
    void getById_notFound_throws() {
        when(eventRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> eventService.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    // ---------- update ----------

    @Test
    void update_capacityBelowBookedSeats_throws() {
        Event event = eventWith(10, 4);                 // 6 seats already booked
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.update(1L, request(5), OWNER, false))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("already booked");

        verify(eventRepository, never()).save(any());
    }

    @Test
    void update_higherCapacity_keepsBookedSeatsCorrect() {
        Event event = eventWith(10, 4);                 // 6 booked
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        EventResponse response = eventService.update(1L, request(20), OWNER, false);

        assertThat(response.capacity()).isEqualTo(20);
        assertThat(response.availableSeats()).isEqualTo(14);   // 20 - 6 booked
        assertThat(response.title()).isEqualTo("Updated title");
    }

    @Test
    void update_otherOrganizersEvent_isForbidden() {
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(eventWith(10, 10)));

        assertThatThrownBy(() -> eventService.update(1L, request(20), OTHER, false))
                .isInstanceOf(ForbiddenException.class);

        verify(eventRepository, never()).save(any());
    }

    @Test
    void update_adminCanModifyAnyEvent() {
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(eventWith(10, 10)));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        EventResponse response = eventService.update(1L, request(20), ADMIN, true);

        assertThat(response.capacity()).isEqualTo(20);
    }

    @Test
    void update_eventWithoutOrganizer_onlyAdminCanModify() {
        Event legacy = eventWith(10, 10);
        legacy.setOrganizer(null);
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(legacy));

        assertThatThrownBy(() -> eventService.update(1L, request(20), OWNER, false))
                .isInstanceOf(ForbiddenException.class);
    }

    // ---------- delete ----------

    @Test
    void delete_owner_success() {
        Event event = eventWith(10, 10);
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(event));
        when(bookingRepository.existsByEventId(1L)).thenReturn(false);

        eventService.delete(1L, OWNER, false);

        verify(eventRepository).delete(event);
    }

    @Test
    void delete_otherOrganizersEvent_isForbidden() {
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(eventWith(10, 10)));

        assertThatThrownBy(() -> eventService.delete(1L, OTHER, false))
                .isInstanceOf(ForbiddenException.class);

        verify(eventRepository, never()).delete(any());
    }

    @Test
    void delete_eventWithBookings_isRejected() {
        when(eventRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(eventWith(10, 8)));
        when(bookingRepository.existsByEventId(1L)).thenReturn(true);

        assertThatThrownBy(() -> eventService.delete(1L, OWNER, false))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("has bookings");

        verify(eventRepository, never()).delete(any());
    }
}