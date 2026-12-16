package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.PricingUnit;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "extra_service", schema = "efikas")
public class ExtraService {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ExtraServiceId\"")
    private Integer extraServiceId;

    @Column(name = "\"Name\"", nullable = false, length = 80)
    private String name;

    @Column(name = "\"Description\"", length = 300)
    private String description;

    @Column(name = "\"Price\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"PricingUnit\"", nullable = false, length = 24)
    private PricingUnit pricingUnit;

    @Column(name = "\"Active\"", nullable = false)
    private boolean active = true;
}
