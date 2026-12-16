package org.unibl.etf.blueStars.models.enums;

/** Lifecycle of a group dossier and its temporary room block. */
public enum ReservationGroupStatus {
    /** Rooms are held for the group until the block deadline. */
    BLOCKED,
    /** Confirmation failed because at least one room is no longer available; rooms stay held for review. */
    NEEDS_REVIEW,
    /** One reservation exists for every room in the group. */
    CONFIRMED,
    /** The block expired or the group was abandoned; rooms are free again. */
    RELEASED;

    public boolean holdsRooms() {
        return this == BLOCKED || this == NEEDS_REVIEW;
    }
}
