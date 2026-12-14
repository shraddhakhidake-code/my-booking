package com.seathold.service;

import com.seathold.model.Hold;
import com.seathold.model.Seat;
import com.seathold.model.SeatStatus;
import com.seathold.repository.HoldRepository;
import com.seathold.repository.SeatRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class BookingService {

    private static final Duration HOLD_DURATION = Duration.ofMinutes(2);
    private final SeatRepository seatRepository;
    private final HoldRepository holdRepository;

    public BookingService(SeatRepository seatRepository, HoldRepository holdRepository) {
        this.seatRepository = seatRepository;
        this.holdRepository = holdRepository;
    }

    @Transactional
    public Map<String, Object> getAllSeats() {
        List<Seat> seats = seatRepository.findAllByOrderByRowLetterAscSeatNumberAsc();
        Instant now = Instant.now();

        for (Seat seat : seats) {
            expireSeatIfNeeded(seat, now);
        }

        return Map.of(
                "serverTime", now.toString(),
                "seats", seats
        );
    }

    @Transactional
    public Map<String, Object> createHold(String userId, List<String> rawSeatIds) {
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing X-User-Id header");
        }
        if (rawSeatIds == null || rawSeatIds.isEmpty() || rawSeatIds.size() > 4) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "You must select between 1 and 4 seats");
        }

        List<String> seatIds = rawSeatIds.stream()
                .map(s -> s.trim().toUpperCase())
                .distinct()
                .toList();

        if (seatIds.size() != rawSeatIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Duplicate seat IDs in request");
        }

        Instant now = Instant.now();
        List<Hold> existingHolds = holdRepository.findByUserIdAndConfirmedFalseAndCancelledFalse(userId);
        for (Hold oldHold : existingHolds) {
            oldHold.setCancelled(true);
            holdRepository.save(oldHold);
        }

        List<String> affectedRows = seatIds.stream()
                .map(id -> id.substring(0, 1))
                .distinct()
                .sorted()
                .toList();

        List<Seat> lockedSeats = seatRepository.findByRowLetterInForUpdate(affectedRows);
        Map<String, Seat> seatMap = lockedSeats.stream()
                .collect(Collectors.toMap(Seat::getId, s -> s));

        for (Seat s : lockedSeats) {
            expireSeatIfNeeded(s, now);
            if (s.getStatus() == SeatStatus.HELD && userId.equals(s.getHeldByUserId())) {
                clearHoldFields(s);
            }
        }

        for (String id : seatIds) {
            Seat seat = seatMap.get(id);
            if (seat == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Seat " + id + " does not exist");
            }
            if (seat.getStatus() != SeatStatus.AVAILABLE) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Seat " + id + " is already " + seat.getStatus().name().toLowerCase());
            }
        }

        validateNoNewLonelySeats(lockedSeats, new HashSet<>(seatIds));

        String holdId = UUID.randomUUID().toString();
        Instant expiresAt = now.plus(HOLD_DURATION);

        for (String id : seatIds) {
            Seat seat = seatMap.get(id);
            seat.setStatus(SeatStatus.HELD);
            seat.setHoldId(holdId);
            seat.setHeldByUserId(userId);
            seat.setHoldExpiresAt(expiresAt);
        }

        seatRepository.saveAll(lockedSeats);
        Hold hold = new Hold(holdId, userId, seatIds, expiresAt);
        holdRepository.save(hold);

        return Map.of(
                "holdId", holdId,
                "expiresAt", expiresAt.toString(),
                "serverTime", now.toString(),
                "seatIds", seatIds
        );
    }

    @Transactional
    public Map<String, Object> confirmHold(String userId, String holdId) {
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing X-User-Id header");
        }

        Hold hold = holdRepository.findByIdForUpdate(holdId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hold not found"));

        if (!hold.getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This hold belongs to another user");
        }

        if (hold.isConfirmed()) {
            return Map.of("status", "BOOKED", "holdId", holdId, "seatIds", hold.getSeatIds());
        }

        Instant now = Instant.now();
        if (hold.isCancelled() || !hold.getExpiresAt().isAfter(now)) {
            List<Seat> seats = seatRepository.findAllById(hold.getSeatIds());
            seats.forEach(s -> expireSeatIfNeeded(s, now));
            seatRepository.saveAll(seats);
            throw new ResponseStatusException(HttpStatus.GONE, "Hold has expired");
        }

        List<Seat> seats = seatRepository.findAllById(hold.getSeatIds());
        for (Seat seat : seats) {
            if (seat.getStatus() != SeatStatus.HELD || !holdId.equals(seat.getHoldId())) {
                throw new ResponseStatusException(HttpStatus.GONE, "Hold is no longer active");
            }
            seat.setStatus(SeatStatus.BOOKED);
            seat.setHoldExpiresAt(null);
        }

        hold.setConfirmed(true);
        seatRepository.saveAll(seats);
        holdRepository.save(hold);

        return Map.of("status", "BOOKED", "holdId", holdId, "seatIds", hold.getSeatIds());
    }

    @Transactional
    public void cancelHold(String userId, String holdId) {
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Missing X-User-Id header");
        }

        Hold hold = holdRepository.findByIdForUpdate(holdId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hold not found"));

        if (!hold.getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This hold belongs to another user");
        }

        if (hold.isConfirmed()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cannot cancel an already confirmed booking");
        }

        hold.setCancelled(true);
        holdRepository.save(hold);

        List<Seat> seats = seatRepository.findAllById(hold.getSeatIds());
        for (Seat seat : seats) {
            if (holdId.equals(seat.getHoldId()) && seat.getStatus() == SeatStatus.HELD) {
                clearHoldFields(seat);
            }
        }
        seatRepository.saveAll(seats);
    }

    private void expireSeatIfNeeded(Seat seat, Instant now) {
        if (seat.getStatus() == SeatStatus.HELD && seat.getHoldExpiresAt() != null && !seat.getHoldExpiresAt().isAfter(now)) {
            clearHoldFields(seat);
        }
    }

    private void clearHoldFields(Seat seat) {
        seat.setStatus(SeatStatus.AVAILABLE);
        seat.setHoldId(null);
        seat.setHeldByUserId(null);
        seat.setHoldExpiresAt(null);
    }

    private void validateNoNewLonelySeats(List<Seat> rowSeats, Set<String> targetSeatIds) {
        Map<String, List<Seat>> byRow = rowSeats.stream()
                .collect(Collectors.groupingBy(Seat::getRowLetter));

        for (Map.Entry<String, List<Seat>> entry : byRow.entrySet()) {
            List<Seat> seats = entry.getValue();
            seats.sort(Comparator.comparingInt(Seat::getSeatNumber));

            boolean[] beforeTaken = new boolean[seats.size()];
            boolean[] afterTaken = new boolean[seats.size()];

            for (int i = 0; i < seats.size(); i++) {
                Seat s = seats.get(i);
                beforeTaken[i] = (s.getStatus() != SeatStatus.AVAILABLE);
                afterTaken[i] = beforeTaken[i] || targetSeatIds.contains(s.getId());
            }

            for (int i = 0; i < seats.size(); i++) {
                boolean wasLonely = isLonely(beforeTaken, i);
                boolean nowLonely = isLonely(afterTaken, i);
                if (!wasLonely && nowLonely) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "This would leave seat " + seats.get(i).getId() + " alone."
                    );
                }
            }
        }
    }

    private boolean isLonely(boolean[] taken, int idx) {
        if (taken[idx]) return false;
        boolean leftBlocked = (idx == 0) || taken[idx - 1];
        boolean rightBlocked = (idx == taken.length - 1) || taken[idx + 1];
        return leftBlocked && rightBlocked;
    }
}
