package com.rishabh.eventhub.service;

import com.rishabh.eventhub.dto.EventRequest;
import com.rishabh.eventhub.dto.EventResponse;
import com.rishabh.eventhub.dto.PageResponse;
import com.rishabh.eventhub.entity.Event;
import com.rishabh.eventhub.entity.User;
import com.rishabh.eventhub.exception.ForbiddenException;
import com.rishabh.eventhub.exception.InvalidRequestException;
import com.rishabh.eventhub.exception.ResourceNotFoundException;
import com.rishabh.eventhub.repository.BookingRepository;
import com.rishabh.eventhub.repository.EventRepository;
import com.rishabh.eventhub.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class EventService {

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("title", "startTime", "price", "venue");

    private final EventRepository eventRepository;
    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;

    @Transactional
    public EventResponse create(String email, EventRequest request) {
        User organizer = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Event event = Event.builder()
                .title(request.title())
                .description(request.description())
                .venue(request.venue())
                .startTime(request.startTime())
                .capacity(request.capacity())
                .availableSeats(request.capacity())
                .price(request.price())
                .organizer(organizer)
                .build();
        return toResponse(eventRepository.save(event));
    }

    @Transactional(readOnly = true)
    public PageResponse<EventResponse> search(String keyword, int page, int size,
                                              String sortBy, String direction) {
        if (!SORTABLE_FIELDS.contains(sortBy)) {
            throw new InvalidRequestException("Cannot sort by: " + sortBy);
        }
        page = Math.max(page, 0);
        size = Math.min(Math.max(size, 1), 50);

        Sort sort = direction.equalsIgnoreCase("desc")
                ? Sort.by(sortBy).descending()
                : Sort.by(sortBy).ascending();
        Pageable pageable = PageRequest.of(page, size, sort);

        Page<Event> result = (keyword == null || keyword.isBlank())
                ? eventRepository.findAll(pageable)
                : eventRepository
                .findByTitleContainingIgnoreCaseOrVenueContainingIgnoreCase(
                        keyword, keyword, pageable);

        return new PageResponse<>(
                result.getContent().stream().map(this::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages(),
                result.isLast());
    }

    @Transactional(readOnly = true)
    public EventResponse getById(Long id) {
        Event event = eventRepository.findById(id)
                .orElseThrow(() -> notFound(id));
        return toResponse(event);
    }

    @Transactional
    public EventResponse update(Long id, EventRequest request, String email, boolean isAdmin) {
        Event event = eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> notFound(id));
        checkCanModify(event, email, isAdmin);

        int booked = event.getCapacity() - event.getAvailableSeats();
        if (request.capacity() < booked) {
            throw new InvalidRequestException(
                    "Capacity cannot be less than already booked seats (" + booked + ")");
        }

        event.setTitle(request.title());
        event.setDescription(request.description());
        event.setVenue(request.venue());
        event.setStartTime(request.startTime());
        event.setCapacity(request.capacity());
        event.setAvailableSeats(request.capacity() - booked);
        event.setPrice(request.price());
        return toResponse(eventRepository.save(event));
    }

    @Transactional
    public void delete(Long id, String email, boolean isAdmin) {
        Event event = eventRepository.findByIdForUpdate(id)
                .orElseThrow(() -> notFound(id));
        checkCanModify(event, email, isAdmin);

        if (bookingRepository.existsByEventId(id)) {
            throw new InvalidRequestException("Cannot delete an event that has bookings");
        }
        eventRepository.delete(event);
    }

    private void checkCanModify(Event event, String email, boolean isAdmin) {
        if (isAdmin) {
            return;
        }
        User organizer = event.getOrganizer();
        if (organizer == null || !organizer.getEmail().equals(email)) {
            throw new ForbiddenException("You can only modify your own events");
        }
    }

    private ResourceNotFoundException notFound(Long id) {
        return new ResourceNotFoundException("Event not found with id " + id);
    }

    private EventResponse toResponse(Event e) {
        Long organizerId = e.getOrganizer() == null ? null : e.getOrganizer().getId();
        return new EventResponse(e.getId(), e.getTitle(), e.getDescription(), e.getVenue(),
                e.getStartTime(), e.getCapacity(), e.getAvailableSeats(), e.getPrice(),
                organizerId);
    }
}