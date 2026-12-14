package com.seathold.repository;

import com.seathold.model.Seat;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SeatRepository extends JpaRepository<Seat, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Seat s WHERE s.rowLetter IN :rows ORDER BY s.rowLetter, s.seatNumber")
    List<Seat> findByRowLetterInForUpdate(@Param("rows") List<String> rows);

    List<Seat> findAllByOrderByRowLetterAscSeatNumberAsc();
}
