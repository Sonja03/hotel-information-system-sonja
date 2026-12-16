package org.unibl.etf.blueStars.repositories;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.unibl.etf.blueStars.models.entities.ReservationGroup;
import org.unibl.etf.blueStars.models.enums.ReservationGroupStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservationGroupRepository extends JpaRepository<ReservationGroup, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select grp from ReservationGroup grp where grp.reservationGroupId = :groupId")
    Optional<ReservationGroup> findByIdForUpdate(Integer groupId);

    List<ReservationGroup> findByStatusInAndCheckOutDateAfterOrderByCheckInDateAscReservationGroupIdAsc(
            Collection<ReservationGroupStatus> statuses, LocalDate checkOutAfter);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select grp from ReservationGroup grp
            where grp.status in (
                org.unibl.etf.blueStars.models.enums.ReservationGroupStatus.BLOCKED,
                org.unibl.etf.blueStars.models.enums.ReservationGroupStatus.NEEDS_REVIEW
            )
              and grp.blockExpiresAt <= :now
            order by grp.reservationGroupId
            """)
    List<ReservationGroup> findExpiredBlocks(Instant now, Pageable pageable);
}
