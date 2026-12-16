package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.BookingSource;
import org.unibl.etf.blueStars.models.enums.ReservationOfferStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "reservation_offer", schema = "efikas")
public class ReservationOffer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ReservationOfferId\"", nullable = false)
    private Integer reservationOfferId;

    @Column(name = "\"OfferCode\"", nullable = false, updatable = false, length = 24)
    private String offerCode;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false, length = 16)
    private ReservationOfferStatus status = ReservationOfferStatus.DRAFT;

    @Column(name = "\"GuestName\"", nullable = false, length = 120)
    private String guestName;

    @Column(name = "\"GuestEmail\"", length = 160)
    private String guestEmail;

    @Column(name = "\"GuestPhone\"", length = 40)
    private String guestPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"BookingSource\"", nullable = false, length = 24)
    private BookingSource bookingSource = BookingSource.RECEPTION;

    @Column(name = "\"ValidUntil\"", nullable = false)
    private Instant validUntil;

    @Column(name = "\"Note\"", length = 300)
    private String note;

    @Column(name = "\"CloseReason\"", length = 300)
    private String closeReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"AcceptedOptionId\"")
    private ReservationOfferOption acceptedOption;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ReservationId\"")
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CreatedBy\"", nullable = false, updatable = false)
    private AppUser createdBy;

    @OneToMany(mappedBy = "offer", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("optionNumber ASC")
    private List<ReservationOfferOption> options = new ArrayList<>();

    @Version
    @Column(name = "\"Version\"", nullable = false)
    private Long version;

    @Column(name = "\"CreatedAt\"", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "\"UpdatedAt\"", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
