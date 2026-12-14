package com.seathold.controller;

import com.seathold.service.BookingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
public class SeatController {

    private final BookingService bookingService;

    public SeatController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping("/seats")
    public ResponseEntity<?> getSeats() {
        return ResponseEntity.ok(bookingService.getAllSeats());
    }

    @PostMapping("/holds")
    public ResponseEntity<?> createHold(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestBody Map<String, List<String>> body) {
        List<String> seatIds = body.get("seatIds");
        return ResponseEntity.status(HttpStatus.CREATED).body(bookingService.createHold(userId, seatIds));
    }

    @PostMapping("/holds/{holdId}/confirm")
    public ResponseEntity<?> confirmHold(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @PathVariable String holdId) {
        return ResponseEntity.ok(bookingService.confirmHold(userId, holdId));
    }

    @DeleteMapping("/holds/{holdId}")
    public ResponseEntity<?> cancelHold(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @PathVariable String holdId) {
        bookingService.cancelHold(userId, holdId);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> handleStatusException(ResponseStatusException ex) {
        String message = ex.getReason() != null ? ex.getReason() : "Request failed";
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("error", message));
    }
}
