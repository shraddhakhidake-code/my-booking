package com.seathold.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.List;

@Entity
@Table(name = "holds")
public class Hold {
    @Id
    private String holdId;

    @Column(nullable = false)
    private String userId;

    @ElementCollection(fetch = FetchType.EAGER)
    private List<String> seatIds;

    @Column(nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private boolean confirmed = false;

    @Column(nullable = false)
    private boolean cancelled = false;

    public Hold() {}

    public Hold(String holdId, String userId, List<String> seatIds, Instant expiresAt) {
        this.holdId = holdId;
        this.userId = userId;
        this.seatIds = seatIds;
        this.expiresAt = expiresAt;
    }

    public String getHoldId() { return holdId; }
    public void setHoldId(String holdId) { this.holdId = holdId; }
    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }
    public List<String> getSeatIds() { return seatIds; }
    public void setSeatIds(List<String> seatIds) { this.seatIds = seatIds; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public boolean isConfirmed() { return confirmed; }
    public void setConfirmed(boolean confirmed) { this.confirmed = confirmed; }
    public boolean isCancelled() { return cancelled; }
    public void setCancelled(boolean cancelled) { this.cancelled = cancelled; }
}
