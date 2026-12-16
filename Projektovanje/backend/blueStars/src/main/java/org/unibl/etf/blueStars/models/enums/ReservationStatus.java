package org.unibl.etf.blueStars.models.enums;

public enum ReservationStatus {
    DRAFT,
    PENDING_DEPOSIT,
    CONFIRMED,
    CHECKED_IN,
    CHECKED_OUT,
    CANCELLED,
    EXPIRED,
    NO_SHOW;

    public boolean blocksAvailability() {
        return this == PENDING_DEPOSIT || this == CONFIRMED || this == CHECKED_IN;
    }
}
