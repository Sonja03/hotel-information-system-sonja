package org.unibl.etf.blueStars.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.unibl.etf.blueStars.models.entities.Reservation;

import java.util.Optional;
import java.util.Collection;
import java.util.List;
import java.time.Instant;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;

@Repository
public interface ReservationRepository extends JpaRepository<Reservation, Integer>, JpaSpecificationExecutor<Reservation> {
    boolean existsByApartmentApartmentIdAndStatusIn(
            Integer apartmentId,
            Collection<ReservationStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select reservation from Reservation reservation where reservation.reservationId = :reservationId")
    Optional<Reservation> findByIdForUpdate(Integer reservationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select reservation from Reservation reservation
            where reservation.status = org.unibl.etf.blueStars.models.enums.ReservationStatus.PENDING_DEPOSIT
              and reservation.depositDueAt <= :now
            order by reservation.apartment.apartmentId, reservation.reservationId
            """)
    List<Reservation> findDueDeposits(Instant now, Pageable pageable);

    @Query("""
            select count(reservation) > 0 from Reservation reservation
            where reservation.apartment.apartmentId = :apartmentId
              and reservation.status in (
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.PENDING_DEPOSIT,
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.CONFIRMED,
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.CHECKED_IN
              )
              and coalesce(reservation.roomAssignedFrom, reservation.checkInDate) < :checkOutDate
              and reservation.checkOutDate > :checkInDate
            """)
    boolean existsBlocking(Integer apartmentId, java.time.LocalDate checkInDate, java.time.LocalDate checkOutDate);

    @Query("""
            select count(reservation) > 0 from Reservation reservation
            where reservation.apartment.apartmentId = :apartmentId
              and reservation.reservationId <> :excludedId
              and reservation.status in (
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.PENDING_DEPOSIT,
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.CONFIRMED,
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.CHECKED_IN
              )
              and coalesce(reservation.roomAssignedFrom, reservation.checkInDate) < :checkOutDate
              and reservation.checkOutDate > :checkInDate
            """)
    boolean existsBlockingExcluding(
            Integer apartmentId,
            java.time.LocalDate checkInDate,
            java.time.LocalDate checkOutDate,
            Integer excludedId
    );

    @Query("""
            select count(reservation) > 0 from Reservation reservation
            where reservation.apartment.apartmentId = :apartmentId
              and reservation.status in (
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.PENDING_DEPOSIT,
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.CONFIRMED,
                  org.unibl.etf.blueStars.models.enums.ReservationStatus.CHECKED_IN
              )
              and coalesce(reservation.roomAssignedFrom, reservation.checkInDate) <= :endDate
              and reservation.checkOutDate > :startDate
            """)
    boolean existsBlockingDuringUnavailability(
            Integer apartmentId,
            java.time.LocalDate startDate,
            java.time.LocalDate endDate
    );
}
