package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "stay_package", schema = "efikas")
public class StayPackage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"StayPackageId\"")
    private Integer stayPackageId;

    @Column(name = "\"Name\"", nullable = false, length = 80)
    private String name;

    @Column(name = "\"Description\"", length = 300)
    private String description;

    @Column(name = "\"Price\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "\"Active\"", nullable = false)
    private boolean active = true;
}
