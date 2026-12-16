package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.PricingUnit;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "reservation_extra_service", schema = "efikas")
public class ReservationExtraService {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ReservationExtraServiceId\"")
    private Long reservationExtraServiceId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ReservationId\"", nullable = false)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ExtraServiceId\"")
    private ExtraService extraService;

    @Column(name = "\"ServiceName\"", nullable = false, length = 80)
    private String serviceName;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"PricingUnit\"", nullable = false, length = 24)
    private PricingUnit pricingUnit;

    @Column(name = "\"UnitPrice\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "\"Quantity\"", nullable = false)
    private Integer quantity;
}
