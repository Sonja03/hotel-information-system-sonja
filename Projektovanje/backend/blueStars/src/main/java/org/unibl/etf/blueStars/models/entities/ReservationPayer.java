package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.PayerType;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "reservation_payer", schema = "efikas")
public class ReservationPayer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ReservationPayerId\"")
    private Integer reservationPayerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ReservationId\"", nullable = false, updatable = false)
    private Reservation reservation;

    @Column(name = "\"Name\"", nullable = false, length = 120)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"PayerType\"", nullable = false, length = 16)
    private PayerType payerType;

    @Column(name = "\"TaxId\"", length = 40)
    private String taxId;

    @Column(name = "\"Email\"", length = 160)
    private String email;

    @Column(name = "\"Address\"", length = 200)
    private String address;

    @Column(name = "\"IsPrimary\"", nullable = false)
    private boolean primary;

    @Column(name = "\"CreatedAt\"", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
