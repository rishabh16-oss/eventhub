package com.rishabh.eventhub;

import com.rishabh.eventhub.dto.BookingRequest;
import com.rishabh.eventhub.entity.Event;
import com.rishabh.eventhub.entity.Role;
import com.rishabh.eventhub.entity.User;
import com.rishabh.eventhub.repository.EventRepository;
import com.rishabh.eventhub.repository.UserRepository;
import com.rishabh.eventhub.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class BookingConcurrencyTest {

    @Autowired private BookingService bookingService;
    @Autowired private EventRepository eventRepository;
    @Autowired private UserRepository userRepository;

    @Test
    void shouldNeverOverbookAnEvent() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        userRepository.save(User.builder()
                .name("Tester").email(email).password("x").role(Role.USER).build());

        Event event = eventRepository.save(Event.builder()
                .title("Race condition test").venue("Test Hall")
                .startTime(LocalDateTime.now().plusDays(5))
                .capacity(5).availableSeats(5)
                .price(BigDecimal.TEN).build());

        int threads = 30;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            pool.submit(() -> {
                ready.countDown();
                go.await();                       // all threads start together
                try {
                    bookingService.book(email, new BookingRequest(event.getId(), 1));
                    successes.incrementAndGet();
                } catch (Exception ignored) {
                    // "Only 0 seats left" is the expected failure
                }
                return null;
            });
        }

        ready.await();
        go.countDown();
        pool.shutdown();
        pool.awaitTermination(60, TimeUnit.SECONDS);

        Event updated = eventRepository.findById(event.getId()).orElseThrow();
        assertThat(successes.get()).isEqualTo(5);
        assertThat(updated.getAvailableSeats()).isEqualTo(0);
    }
}