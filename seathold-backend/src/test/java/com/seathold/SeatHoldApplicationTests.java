package com.seathold;

import com.seathold.model.Seat;
import com.seathold.model.SeatStatus;
import com.seathold.repository.SeatRepository;
import com.seathold.service.BookingService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class SeatHoldApplicationTests {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private SeatRepository seatRepository;

    @Test
    void testRule3_SanitizedSeedData() {
        List<Seat> seats = seatRepository.findAll();
        assertEquals(32, seats.size(), "Must load exactly 32 valid seats across rows A-D");
        assertTrue(seatRepository.findById("E1").isEmpty(), "Row E must be excluded");
        assertTrue(seatRepository.findById("D9").isEmpty(), "Seat D9 must be excluded");
        assertEquals(550, seatRepository.findById("A2").orElseThrow().getPrice());
        assertEquals(500, seatRepository.findById("A5").orElseThrow().getPrice());
        assertEquals(SeatStatus.BOOKED, seatRepository.findById("B6").orElseThrow().getStatus());
        assertEquals(SeatStatus.AVAILABLE, seatRepository.findById("C5").orElseThrow().getStatus());
    }

    @Test
    void testRule2_RejectLonelySeat() {
        // Row A has A1 available; selecting A2 leaves A1 alone on the left edge
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                bookingService.createHold("user-lonely", List.of("A2"))
        );
        assertEquals(400, ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("A1"));
    }

    @Test
    void testAllOrNothingValidation() {
        // A7 is already BOOKED in seed data; requesting A6 and A7 must fail and hold neither
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                bookingService.createHold("user-atomic", List.of("A6", "A7"))
        );
        assertEquals(409, ex.getStatusCode().value());
        assertEquals(SeatStatus.AVAILABLE, seatRepository.findById("A6").orElseThrow().getStatus());
    }

    @Test
    void testIdempotentConfirmAndOwnership() {
        Map<String, Object> hold = bookingService.createHold("user-owner", List.of("D1", "D2"));
        String holdId = (String) hold.get("holdId");

        // Different user cannot confirm
        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class, () ->
                bookingService.confirmHold("user-intruder", holdId)
        );
        assertEquals(403, forbidden.getStatusCode().value());

        // Owner confirms twice safely
        Map<String, Object> res1 = bookingService.confirmHold("user-owner", holdId);
        Map<String, Object> res2 = bookingService.confirmHold("user-owner", holdId);
        assertEquals("BOOKED", res1.get("status"));
        assertEquals("BOOKED", res2.get("status"));
    }

    @Test
    void testRule1_ConcurrentHoldOnlyOneWins() throws Exception {
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            final String uid = "race-user-" + i;
            futures.add(pool.submit(() -> {
                startGate.await();
                try {
                    bookingService.createHold(uid, List.of("C1", "C2"));
                    return 201;
                } catch (ResponseStatusException e) {
                    return e.getStatusCode().value();
                }
            }));
        }

        startGate.countDown();
        int wins = 0;
        int conflicts = 0;
        for (Future<Integer> f : futures) {
            int code = f.get();
            if (code == 201) wins++;
            else if (code == 409) conflicts++;
        }
        pool.shutdown();

        assertEquals(1, wins, "Exactly one user should win the concurrent hold");
        assertEquals(threads - 1, conflicts, "All other users must receive 409 Conflict");
    }
}
