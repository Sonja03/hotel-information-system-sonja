package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.BookingSource;
import org.unibl.etf.blueStars.models.enums.ReservationGroupStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Entity
@Table(name = "reservation_group", schema = "efikas")
public class ReservationGroup {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ReservationGroupId\"", nullable = false)
    private Integer reservationGroupId;

    @Column(name = "\"GroupCode\"", nullable = false, updatable = false, length = 24)
    private String groupCode;

    @Column(name = "\"Name\"", nullable = false, length = 120)
    private String name;

    @Column(name = "\"ContactName\"", nullable = false, length = 120)
    private String contactName;

    @Column(name = "\"ContactPhone\"", length = 40)
    private String contactPhone;

    @Column(name = "\"ContactEmail\"", length = 160)
    private String contactEmail;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"BookingSource\"", nullable = false, length = 24)
    private BookingSource bookingSource = BookingSource.RECEPTION;

    @Column(name = "\"CheckInDate\"", nullable = false)
    private LocalDate checkInDate;

    @Column(name = "\"CheckOutDate\"", nullable = false)
    private LocalDate checkOutDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false, length = 24)
    private ReservationGroupStatus status = ReservationGroupStatus.BLOCKED;

    @Column(name = "\"BlockExpiresAt\"")
    private Instant blockExpiresAt;

    @Column(name = "\"Note\"", length = 300)
    private String note;

    @Column(name = "\"ReviewReason\"", length = 500)
    private String reviewReason;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CreatedBy\"", nullable = false, updatable = false)
    private AppUser createdBy;

    @OneToMany(mappedBy = "group", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("reservationGroupRoomId ASC")
    private List<ReservationGroupRoom> rooms = new ArrayList<>();

    @Version
    @Column(name = "\"Version\"", nullable = false)
    private Long version;

    @Column(name = "\"CreatedAt\"", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "\"UpdatedAt\"", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }
}
