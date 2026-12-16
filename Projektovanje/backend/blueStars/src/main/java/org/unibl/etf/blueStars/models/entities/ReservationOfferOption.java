package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "reservation_offer_option", schema = "efikas")
public class ReservationOfferOption {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ReservationOfferOptionId\"", nullable = false)
    private Integer reservationOfferOptionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ReservationOfferId\"", nullable = false, updatable = false)
    private ReservationOffer offer;

    @Column(name = "\"OptionNumber\"", nullable = false, updatable = false)
    private Integer optionNumber;

    @Column(name = "\"Label\"", length = 80)
    private String label;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ApartmentId\"", nullable = false, updatable = false)
    private Apartment apartment;

    @Column(name = "\"CheckInDate\"", nullable = false, updatable = false)
    private LocalDate checkInDate;

    @Column(name = "\"CheckOutDate\"", nullable = false, updatable = false)
    private LocalDate checkOutDate;

    @Column(name = "\"AdultCount\"", nullable = false, updatable = false)
    private Integer adultCount;

    @Column(name = "\"ChildCount\"", nullable = false, updatable = false)
    private Integer childCount;

    /** The booking request as JSON, replayed when the guest accepts this option. */
    @Column(name = "\"BookingRequest\"", nullable = false, updatable = false, columnDefinition = "text")
    private String bookingRequest;

    /** Price breakdown as JSON at the time the option was quoted. */
    @Column(name = "\"PricingSnapshot\"", nullable = false, updatable = false, columnDefinition = "text")
    private String pricingSnapshot;

    @Column(name = "\"QuotedTotal\"", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal quotedTotal;

    @Column(name = "\"QuotedDeposit\"", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal quotedDeposit;

    @Column(name = "\"CreatedAt\"", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }
}
