package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.GuestEmailChannel;
import org.unibl.etf.blueStars.models.enums.GuestEmailKind;
import org.unibl.etf.blueStars.models.enums.GuestEmailStatus;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "guest_email", schema = "efikas")
public class GuestEmail {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"GuestEmailId\"", nullable = false)
    private Long guestEmailId;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Kind\"", nullable = false, length = 32)
    private GuestEmailKind kind;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ReservationOfferId\"")
    private ReservationOffer offer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ReservationId\"")
    private Reservation reservation;

    @Column(name = "\"Recipient\"", nullable = false, length = 160)
    private String recipient;

    @Column(name = "\"Subject\"", nullable = false, length = 200)
    private String subject;

    @Column(name = "\"Body\"", nullable = false, columnDefinition = "text")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Channel\"", nullable = false, length = 16)
    private GuestEmailChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false, length = 16)
    private GuestEmailStatus status;

    @Column(name = "\"ErrorMessage\"", length = 500)
    private String errorMessage;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"SentBy\"", nullable = false)
    private AppUser sentBy;

    @Column(name = "\"CreatedAt\"", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
