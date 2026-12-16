package org.unibl.etf.blueStars.models.entities;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.unibl.etf.blueStars.models.enums.ChargeCategory;

import java.io.Serializable;
import java.util.Objects;

@Getter
@Setter
@Entity
@Table(name = "reservation_charge_assignment", schema = "efikas")
@IdClass(ReservationChargeAssignment.Key.class)
public class ReservationChargeAssignment {
    @Id
    @Column(name = "\"ReservationId\"")
    private Integer reservationId;

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "\"ChargeCategory\"", length = 24)
    private ChargeCategory chargeCategory;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ReservationPayerId\"", nullable = false)
    private ReservationPayer payer;

    public static class Key implements Serializable {
        private Integer reservationId;
        private ChargeCategory chargeCategory;

        public Key() {
        }

        public Key(Integer reservationId, ChargeCategory chargeCategory) {
            this.reservationId = reservationId;
            this.chargeCategory = chargeCategory;
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && Objects.equals(reservationId, key.reservationId)
                    && chargeCategory == key.chargeCategory;
        }

        @Override
        public int hashCode() {
            return Objects.hash(reservationId, chargeCategory);
        }
    }
}
