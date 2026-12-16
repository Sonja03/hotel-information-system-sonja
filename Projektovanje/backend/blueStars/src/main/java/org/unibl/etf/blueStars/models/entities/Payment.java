package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.unibl.etf.blueStars.models.enums.PaymentMethod;
import org.unibl.etf.blueStars.models.enums.PaymentType;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "payment", schema = "efikas")
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"PaymentId\"", nullable = false)
    private Long paymentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ReservationId\"", nullable = false)
    private Reservation reservation;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Type\"", nullable = false, length = 24)
    private PaymentType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Method\"", length = 24)
    private PaymentMethod method;

    @Column(name = "\"Amount\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ReferencedPaymentId\"")
    private Payment referencedPayment;

    /** Payer the money came from or went back to; empty means the primary payer. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ReservationPayerId\"")
    private ReservationPayer payer;

    @Column(name = "\"Reference\"", length = 100)
    private String reference;

    @Column(name = "\"Reason\"", nullable = false, length = 300)
    private String reason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"RecordedBy\"", nullable = false)
    private AppUser recordedBy;

    @CreationTimestamp
    @Column(name = "\"RecordedAt\"", nullable = false, updatable = false)
    private Instant recordedAt;
}
