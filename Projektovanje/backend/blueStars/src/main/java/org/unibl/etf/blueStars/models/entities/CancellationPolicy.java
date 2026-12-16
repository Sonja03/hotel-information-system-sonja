package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "cancellation_policy", schema = "efikas")
public class CancellationPolicy {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"CancellationPolicyId\"")
    private Integer cancellationPolicyId;

    @Column(name = "\"Name\"", nullable = false, length = 80)
    private String name;

    @Column(name = "\"Description\"", length = 300)
    private String description;

    /** Cancelling at least this many days before arrival is free. */
    @Column(name = "\"FreeCancellationDays\"", nullable = false)
    private Integer freeCancellationDays;

    @Column(name = "\"LateCancellationPercent\"", nullable = false, precision = 5, scale = 2)
    private BigDecimal lateCancellationPercent;

    @Column(name = "\"NoShowPercent\"", nullable = false, precision = 5, scale = 2)
    private BigDecimal noShowPercent;

    /** When true, the late-cancellation percentage applies at any time. */
    @Column(name = "\"NonRefundable\"", nullable = false)
    private boolean nonRefundable;

    @Column(name = "\"IsDefault\"", nullable = false)
    private boolean defaultPolicy;

    @Column(name = "\"Active\"", nullable = false)
    private boolean active = true;
}
