package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.unibl.etf.blueStars.models.entities.ReservationExtraService;

import java.util.List;

public interface ReservationExtraServiceRepository extends JpaRepository<ReservationExtraService, Long> {
    List<ReservationExtraService> findByReservationReservationIdOrderByReservationExtraServiceIdAsc(Integer reservationId);
}
