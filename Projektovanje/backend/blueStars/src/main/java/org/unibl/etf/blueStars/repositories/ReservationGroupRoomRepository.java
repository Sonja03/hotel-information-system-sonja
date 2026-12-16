package org.unibl.etf.blueStars.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.unibl.etf.blueStars.models.entities.ReservationGroupRoom;

import java.time.LocalDate;

public interface ReservationGroupRoomRepository extends JpaRepository<ReservationGroupRoom, Integer> {
    /** True when another open group block holds the room during the stay. */
    @Query("""
            select count(room) > 0 from ReservationGroupRoom room
            where room.apartment.apartmentId = :apartmentId
              and room.group.status in (
                  org.unibl.etf.blueStars.models.enums.ReservationGroupStatus.BLOCKED,
                  org.unibl.etf.blueStars.models.enums.ReservationGroupStatus.NEEDS_REVIEW
              )
              and (:excludedGroupId is null or room.group.reservationGroupId <> :excludedGroupId)
              and room.group.checkInDate < :checkOutDate
              and room.group.checkOutDate > :checkInDate
            """)
    boolean existsOpenBlock(Integer apartmentId, LocalDate checkInDate, LocalDate checkOutDate, Integer excludedGroupId);
}
