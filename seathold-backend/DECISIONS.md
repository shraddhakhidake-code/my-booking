# DECISIONS.md

## 1. Holding again
**Decision:** Replace the old hold.
**Why:** When a user already holds seats and clicks Hold on a new selection, the backend automatically cancels their previous hold and frees those seats before creating the new hold. This prevents a single user from hoarding multiple seat blocks while keeping the user experience seamless when changing seats.

## 2. Impossible request (3 seats out of 4 free)
**Decision:** Reject with HTTP 400.
**Why:** Allowing a user to book 3 out of 4 contiguous free seats leaves a single orphan seat that violates the theatre's lonely-seat rule. Rejecting with a clear message prompts the user to select 2 or 4 seats instead.

## 3. Server restart during an active hold
**Decision:** Keep the hold until its original `expiresAt` timestamp.
**Why:** Because holds and `holdExpiresAt` timestamps are persisted in MySQL, surviving holds remain valid for their remaining duration and expire automatically once `Instant.now()` exceeds `holdExpiresAt`.
