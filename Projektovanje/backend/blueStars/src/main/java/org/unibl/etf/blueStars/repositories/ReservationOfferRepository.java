package org.unibl.etf.blueStars.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.unibl.etf.blueStars.models.entities.ReservationOffer;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ReservationOfferRepository extends JpaRepository<ReservationOffer, Integer>,
        JpaSpecificationExecutor<ReservationOffer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select offer from ReservationOffer offer where offer.reservationOfferId = :offerId")
    Optional<ReservationOffer> findByIdForUpdate(Integer offerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select offer from ReservationOffer offer
            where offer.status in (
                org.unibl.etf.blueStars.models.enums.ReservationOfferStatus.DRAFT,
                org.unibl.etf.blueStars.models.enums.ReservationOfferStatus.SENT
            )
              and (offer.validUntil <= :now or not exists (
                  select option.reservationOfferOptionId from ReservationOfferOption option
                  where option.offer = offer and option.checkInDate >= :today
              ))
            order by offer.reservationOfferId
            """)
    List<ReservationOffer> findLapsed(Instant now, java.time.LocalDate today, Pageable pageable);
}
