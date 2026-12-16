package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.unibl.etf.blueStars.models.entities.ReservationPayer;

import java.util.List;
import java.util.Optional;

public interface ReservationPayerRepository extends JpaRepository<ReservationPayer, Integer> {
    List<ReservationPayer> findByReservationReservationIdOrderByReservationPayerIdAsc(Integer reservationId);

    Optional<ReservationPayer> findByReservationPayerIdAndReservationReservationId(Integer payerId, Integer reservationId);

    boolean existsByReservationReservationIdAndNameIgnoreCaseAndReservationPayerIdNot(
            Integer reservationId, String name, Integer payerId);

    boolean existsByReservationReservationIdAndNameIgnoreCase(Integer reservationId, String name);
}
