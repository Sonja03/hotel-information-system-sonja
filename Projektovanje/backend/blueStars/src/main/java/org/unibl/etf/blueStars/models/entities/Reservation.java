package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.enums.BoardType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "reservation", schema = "efikas")
public class Reservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ReservationId\"", nullable = false)
    private Integer reservationId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ApartmentId\"", nullable = false)
    private Apartment apartment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ApartmentTypeSnapshotId\"", nullable = false, updatable = false)
    private ApartmentType apartmentTypeSnapshot;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"GuestId\"")
    private GuestsBook guest;

    @Column(name = "\"GuestQuantity\"", nullable = false)
    private Integer guestQuantity;

    @Column(name = "\"CheckInDate\"", nullable = false)
    private LocalDate checkInDate;

    @Column(name = "\"CheckOutDate\"", nullable = false)
    private LocalDate checkOutDate;

    @Column(name = "\"RoomAssignedFrom\"")
    private LocalDate roomAssignedFrom;

    @Column(name = "\"NightlyRate\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal nightlyRate;

    @Column(name = "\"ConfirmationCode\"", nullable = false, updatable = false, length = 24)
    private String confirmationCode;

    @Column(name = "\"AdultCount\"", nullable = false)
    private Integer adultCount = 1;

    @Column(name = "\"ChildCount\"", nullable = false)
    private Integer childCount = 0;

    @Column(name = "\"RatePlanName\"", nullable = false, length = 80)
    private String ratePlanName;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"BoardType\"", nullable = false, length = 32)
    private BoardType boardType;

    @Column(name = "\"BoardSupplementPerNight\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal boardSupplementPerNight;

    @Column(name = "\"PackageName\"", length = 80)
    private String packageName;

    @Column(name = "\"PackagePrice\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal packagePrice;

    @Column(name = "\"PromotionCode\"", length = 40)
    private String promotionCode;

    @Column(name = "\"PromotionDiscount\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal promotionDiscount;

    @Column(name = "\"VoucherCode\"", length = 40)
    private String voucherCode;

    @Column(name = "\"VoucherAmount\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal voucherAmount;

    @Column(name = "\"DepositRequired\"", nullable = false, precision = 12, scale = 2)
    private BigDecimal depositRequired;

    @Column(name = "\"DepositDueAt\"")
    private Instant depositDueAt;

    @Column(name = "\"CancellationPolicyName\"", updatable = false, length = 80)
    private String cancellationPolicyName;

    @Column(name = "\"FreeCancellationDays\"", updatable = false)
    private Integer freeCancellationDays;

    @Column(name = "\"LateCancellationPercent\"", updatable = false, precision = 5, scale = 2)
    private BigDecimal lateCancellationPercent;

    @Column(name = "\"NoShowPercent\"", updatable = false, precision = 5, scale = 2)
    private BigDecimal noShowPercent;

    @Column(name = "\"NonRefundable\"", updatable = false)
    private Boolean nonRefundable;

    /** Amount the hotel keeps after a cancellation or no-show; fixed when the reservation closes. */
    @Column(name = "\"PenaltyAmount\"", precision = 12, scale = 2)
    private BigDecimal penaltyAmount;

    @Column(name = "\"PenaltyPercent\"", precision = 5, scale = 2)
    private BigDecimal penaltyPercent;

    @Column(name = "\"ClosedAt\"")
    private Instant closedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ReservationGroupId\"", updatable = false)
    private ReservationGroup group;

    @Embedded
    private BookingContact contact;

    @Column(name = "\"Note\"", length = 256)
    private String note;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"TypeId\"")
    private ReservationType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false, length = 32)
    private ReservationStatus status = ReservationStatus.CONFIRMED;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CreatedBy\"", nullable = false)
    private AppUser createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"CheckInClaimedBy\"")
    private AppUser checkInClaimedBy;

    @Column(name = "\"CheckInClaimedAt\"")
    private Instant checkInClaimedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"CheckedInBy\"")
    private AppUser checkedInBy;

    @Column(name = "\"CheckedInAt\"")
    private Instant checkedInAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"CheckedOutBy\"")
    private AppUser checkedOutBy;

    @Column(name = "\"CheckedOutAt\"")
    private Instant checkedOutAt;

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
