package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.requests.CreateReservationRequest;
import org.unibl.etf.blueStars.models.requests.JoinReservationWaitlistRequest;
import org.unibl.etf.blueStars.models.responses.ReservationWaitlistResponse;
import org.unibl.etf.blueStars.repositories.AppUserRepository;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ReservationWaitlistService {
    private static final ZoneId HOTEL_ZONE = ZoneId.of("Europe/Sarajevo");
    private final JdbcClient jdbc;
    private final AppUserRepository users;

    @Transactional(readOnly = true)
    public List<ReservationWaitlistResponse> list(boolean includeClosed) {
        return jdbc.sql("""
                SELECT * FROM efikas.reservation_waitlist
                WHERE :includeClosed OR (closed_at IS NULL AND check_in_date >= :today)
                ORDER BY check_in_date, created_at, id
                """)
                .param("includeClosed", includeClosed)
                .param("today", LocalDate.now(HOTEL_ZONE))
                .query(ReservationWaitlistResponse.class).list();
    }

    @Transactional(readOnly = true)
    public ReservationWaitlistResponse find(Integer id) {
        return requireEntry(id, false);
    }

    @Transactional
    public ReservationWaitlistResponse join(JoinReservationWaitlistRequest request, String actorEmail) {
        if (request.checkInDate().isBefore(LocalDate.now(HOTEL_ZONE))
                || !request.checkOutDate().isAfter(request.checkInDate())) {
            throw new IllegalArgumentException("Select a valid stay period for the waitlist.");
        }
        String phone = optional(request.phone());
        String email = optional(request.email());
        if (phone == null && email == null) {
            throw new IllegalArgumentException("Enter a phone number or email for the waitlist.");
        }
        Integer actor = users.findByEmailIgnoreCase(actorEmail)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found.")).getUserId();
        return jdbc.sql("""
                INSERT INTO efikas.reservation_waitlist
                    (check_in_date, check_out_date, adult_count, child_count, contact_name, phone, email, note, created_by)
                VALUES (:arrival, :departure, :adults, :children, :name, :phone, :email, :note, :actor)
                RETURNING *
                """).param("arrival", request.checkInDate()).param("departure", request.checkOutDate())
                .param("adults", request.adultCount()).param("children", request.childCount())
                .param("name", request.contactName().trim()).param("phone", phone).param("email", email)
                .param("note", optional(request.note())).param("actor", actor)
                .query(ReservationWaitlistResponse.class).single();
    }

    @Transactional
    public ReservationWaitlistResponse close(Integer id) {
        ReservationWaitlistResponse entry = requireEntry(id, true);
        if (entry.closedAt() != null) {
            return entry;
        }
        return jdbc.sql("""
                UPDATE efikas.reservation_waitlist SET closed_at = clock_timestamp()
                WHERE id = :id RETURNING *
                """).param("id", id).query(ReservationWaitlistResponse.class).single();
    }

    void validateBooking(CreateReservationRequest booking, boolean lock) {
        if (booking.waitlistId() == null) {
            return;
        }
        ReservationWaitlistResponse entry = requireEntry(booking.waitlistId(), lock);
        if (entry.closedAt() != null || entry.checkInDate().isBefore(LocalDate.now(HOTEL_ZONE))) {
            throw new DomainConflictException("The waitlist entry is closed or its arrival date has passed.");
        }
        if (!entry.checkInDate().equals(booking.checkInDate()) || !entry.checkOutDate().equals(booking.checkOutDate())
                || !entry.adultCount().equals(booking.adultCount()) || !entry.childCount().equals(booking.childCount())) {
            throw new DomainConflictException("The stay dates and guest counts must match the selected waitlist entry.");
        }
    }

    void linkBooking(Integer id, Integer reservationId) {
        if (id != null) {
            jdbc.sql("""
                    UPDATE efikas.reservation_waitlist SET reservation_id = :reservation, closed_at = clock_timestamp()
                    WHERE id = :id
                    """).param("reservation", reservationId).param("id", id).update();
        }
    }

    private ReservationWaitlistResponse requireEntry(Integer id, boolean lock) {
        String sql = "SELECT * FROM efikas.reservation_waitlist WHERE id = :id";
        return jdbc.sql(lock ? sql + " FOR UPDATE" : sql)
                .param("id", id).query(ReservationWaitlistResponse.class).optional()
                .orElseThrow(() -> new EntityNotFoundException("Waitlist entry not found."));
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
