package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.unibl.etf.blueStars.models.entities.GuestEmail;

import java.util.List;

public interface GuestEmailRepository extends JpaRepository<GuestEmail, Long> {
    List<GuestEmail> findByOfferReservationOfferIdOrderByCreatedAtDescGuestEmailIdDesc(Integer offerId);

    List<GuestEmail> findByReservationReservationIdOrderByCreatedAtDescGuestEmailIdDesc(Integer reservationId);
}
