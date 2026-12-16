package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "voucher", schema = "efikas")
public class Voucher {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"VoucherId\"")
    private Integer voucherId;

    @Column(name = "\"Code\"", nullable = false, length = 40)
    private String code;

    @Column(name = "\"Amount\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "\"Active\"", nullable = false)
    private boolean active = true;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"RedeemedReservationId\"")
    private Reservation redeemedReservation;
}
