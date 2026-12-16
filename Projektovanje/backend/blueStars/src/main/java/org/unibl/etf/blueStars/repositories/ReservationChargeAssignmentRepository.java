package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.unibl.etf.blueStars.models.entities.ReservationChargeAssignment;

import java.util.List;

public interface ReservationChargeAssignmentRepository
        extends JpaRepository<ReservationChargeAssignment, ReservationChargeAssignment.Key> {
    List<ReservationChargeAssignment> findByReservationId(Integer reservationId);
}
