package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.DiscountType;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "promotion", schema = "efikas")
public class Promotion {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"PromotionId\"")
    private Integer promotionId;

    @Column(name = "\"Code\"", nullable = false, length = 40)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"DiscountType\"", nullable = false, length = 16)
    private DiscountType discountType;

    @Column(name = "\"Value\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal value;

    @Column(name = "\"Active\"", nullable = false)
    private boolean active = true;
}
