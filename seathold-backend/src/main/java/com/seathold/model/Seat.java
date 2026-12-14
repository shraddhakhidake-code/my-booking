package com.seathold.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "seats")
public class Seat {
    @Id
    private String id;

    @Column(name = "row_letter", nullable = false)
    private String rowLetter;

    @Column(name = "seat_number", nullable = false)
    private int seatNumber;

    @Column(nullable = false)
    private int price;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SeatStatus status;

    private String holdId;
    private String heldByUserId;
    private Instant holdExpiresAt;

    public Seat() {}

    public Seat(String id, String rowLetter, int seatNumber, int price, SeatStatus status) {
        this.id = id;
        this.rowLetter = rowLetter;
        this.seatNumber = seatNumber;
        this.price = price;
        this.status = status;
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getRowLetter() { return rowLetter; }
    public void setRowLetter(String rowLetter) { this.rowLetter = rowLetter; }
    public int getSeatNumber() { return seatNumber; }
    public void setSeatNumber(int seatNumber) { this.seatNumber = seatNumber; }
    public int getPrice() { return price; }
    public void setPrice(int price) { this.price = price; }
    public SeatStatus getStatus() { return status; }
    public void setStatus(SeatStatus status) { this.status = status; }
    public String getHoldId() { return holdId; }
    public void setHoldId(String holdId) { this.holdId = holdId; }
    public String getHeldByUserId() { return heldByUserId; }
    public void setHeldByUserId(String heldByUserId) { this.heldByUserId = heldByUserId; }
    public Instant getHoldExpiresAt() { return holdExpiresAt; }
    public void setHoldExpiresAt(Instant holdExpiresAt) { this.holdExpiresAt = holdExpiresAt; }
}
