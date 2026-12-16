package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.BoardType;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "rate_plan", schema = "efikas")
public class RatePlan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"RatePlanId\"")
    private Integer ratePlanId;

    @Column(name = "\"Name\"", nullable = false, length = 80)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"BoardType\"", nullable = false, length = 32)
    private BoardType boardType;

    @Column(name = "\"BoardSupplementPerNight\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal boardSupplementPerNight;

    @Column(name = "\"Active\"", nullable = false)
    private boolean active = true;

    /** Terms copied onto reservations with this tariff; the default policy applies when empty. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"CancellationPolicyId\"")
    private CancellationPolicy cancellationPolicy;
}
