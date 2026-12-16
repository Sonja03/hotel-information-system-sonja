package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "reservation_group_room", schema = "efikas")
public class ReservationGroupRoom {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ReservationGroupRoomId\"", nullable = false)
    private Integer reservationGroupRoomId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ReservationGroupId\"", nullable = false, updatable = false)
    private ReservationGroup group;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ApartmentId\"", nullable = false)
    private Apartment apartment;

    @Column(name = "\"AdultCount\"", nullable = false)
    private Integer adultCount;

    @Column(name = "\"ChildCount\"", nullable = false)
    private Integer childCount = 0;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"RatePlanId\"", nullable = false)
    private RatePlan ratePlan;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"StayPackageId\"")
    private StayPackage stayPackage;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ReservationId\"")
    private Reservation reservation;
}
