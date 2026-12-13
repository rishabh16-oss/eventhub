package com.rishabh.eventhub.service;

import com.rishabh.eventhub.dto.EventRequest;
import com.rishabh.eventhub.dto.EventResponse;
import com.rishabh.eventhub.entity.Event;
import com.rishabh.eventhub.exception.InvalidRequestException;
import com.rishabh.eventhub.exception.ResourceNotFoundException;
import com.rishabh.eventhub.repository.EventRepository;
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

    @Mock private EventRepository eventRepository;
    @InjectMocks private EventService eventService;

    private EventRequest request(int capacity) {
        return new EventRequest("Updated title", "desc", "Indore Hub",
                LocalDateTime.now().plusDays(10), capacity, new BigDecimal("150.00"));
    }

    private Event eventWith(int capacity, int available) {
        return Event.builder().id(1L).title("Old title").venue("Old venue")
                .startTime(LocalDateTime.now().plusDays(5))
                .capacity(capacity).availableSeats(available)
                .price(BigDecimal.TEN).build();
    }

    @Test
    void getById_notFound_throws() {
        when(eventRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> eventService.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void update_capacityBelowBookedSeats_throws() {
        Event event = eventWith(10, 4);                 // 6 seats already booked
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));

        assertThatThrownBy(() -> eventService.update(1L, request(5)))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("already booked");

        verify(eventRepository, never()).save(any());
    }

    @Test
    void update_higherCapacity_keepsBookedSeatsCorrect() {
        Event event = eventWith(10, 4);                 // 6 booked
        when(eventRepository.findById(1L)).thenReturn(Optional.of(event));
        when(eventRepository.save(any(Event.class))).thenAnswer(inv -> inv.getArgument(0));

        EventResponse response = eventService.update(1L, request(20));

        assertThat(response.capacity()).isEqualTo(20);
        assertThat(response.availableSeats()).isEqualTo(14);   // 20 - 6 booked
        assertThat(response.title()).isEqualTo("Updated title");
    }
}