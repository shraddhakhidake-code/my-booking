package com.seathold.repository;

import com.seathold.model.Hold;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface HoldRepository extends JpaRepository<Hold, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT h FROM Hold h WHERE h.holdId = :holdId")
    Optional<Hold> findByIdForUpdate(@Param("holdId") String holdId);

    List<Hold> findByUserIdAndConfirmedFalseAndCancelledFalse(String userId);
}
