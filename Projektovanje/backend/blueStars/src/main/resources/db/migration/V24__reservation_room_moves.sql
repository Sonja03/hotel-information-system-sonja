ALTER TABLE efikas.reservation ADD COLUMN "RoomAssignedFrom" date;
ALTER TABLE efikas.reservation ADD CONSTRAINT reservation_room_assigned_period_check CHECK (
    "RoomAssignedFrom" IS NULL OR ("RoomAssignedFrom" >= "CheckInDate" AND "RoomAssignedFrom" < "CheckOutDate")
);

CREATE OR REPLACE FUNCTION efikas.guard_reservation_availability()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    from_date date := COALESCE(NEW."RoomAssignedFrom", NEW."CheckInDate");
BEGIN
    IF TG_OP = 'UPDATE' AND OLD."ApartmentId" <> NEW."ApartmentId" THEN
        PERFORM pg_advisory_xact_lock(903, LEAST(OLD."ApartmentId", NEW."ApartmentId"));
        PERFORM pg_advisory_xact_lock(903, GREATEST(OLD."ApartmentId", NEW."ApartmentId"));
        IF OLD."Status" NOT IN ('CONFIRMED', 'PENDING_DEPOSIT', 'CHECKED_IN') THEN
            RAISE EXCEPTION 'A terminal reservation cannot be moved.' USING ERRCODE = '23514';
        END IF;
        IF OLD."Status" = 'CHECKED_IN' AND NEW."RoomAssignedFrom" IS DISTINCT FROM
                (clock_timestamp() AT TIME ZONE 'Europe/Sarajevo')::date THEN
            RAISE EXCEPTION 'A move during the stay must begin on the hotel business date.' USING ERRCODE = '23514';
        END IF;
    ELSE
        PERFORM pg_advisory_xact_lock(903, NEW."ApartmentId");
    END IF;

    IF NEW."Status" IN ('PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN') THEN
        IF EXISTS (
            SELECT 1 FROM efikas.reservation existing
            WHERE existing."ApartmentId" = NEW."ApartmentId"
              AND existing."ReservationId" <> COALESCE(NEW."ReservationId", -1)
              AND existing."Status" IN ('PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN')
              AND COALESCE(existing."RoomAssignedFrom", existing."CheckInDate") < NEW."CheckOutDate"
              AND existing."CheckOutDate" > from_date
        ) THEN
            RAISE EXCEPTION 'The apartment already has a blocking reservation for this period.' USING ERRCODE = '23P01';
        END IF;
        IF EXISTS (
            SELECT 1 FROM efikas.apartment_unavailability period
            WHERE period."ApartmentId" = NEW."ApartmentId"
              AND period."StartDate" < NEW."CheckOutDate" AND period."EndDate" >= from_date
        ) THEN
            RAISE EXCEPTION 'The apartment is out of order during this period.' USING ERRCODE = '23P01';
        END IF;
    END IF;
    RETURN NEW;
END $$;

DROP TRIGGER trg_guard_reservation_availability ON efikas.reservation;
CREATE TRIGGER trg_guard_reservation_availability
BEFORE INSERT OR UPDATE OF "ApartmentId", "CheckInDate", "CheckOutDate", "Status", "RoomAssignedFrom"
ON efikas.reservation FOR EACH ROW EXECUTE FUNCTION efikas.guard_reservation_availability();

CREATE OR REPLACE FUNCTION efikas.guard_apartment_unavailability()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM pg_advisory_xact_lock(903, NEW."ApartmentId");
    IF EXISTS (
        SELECT 1 FROM efikas.apartment_unavailability existing
        WHERE existing."ApartmentId" = NEW."ApartmentId"
          AND existing."ApartmentUnavailabilityId" <> COALESCE(NEW."ApartmentUnavailabilityId", -1)
          AND existing."StartDate" <= NEW."EndDate" AND existing."EndDate" >= NEW."StartDate"
    ) THEN
        RAISE EXCEPTION 'The apartment already has an overlapping unavailability period.' USING ERRCODE = '23P01';
    END IF;
    IF EXISTS (
        SELECT 1 FROM efikas.reservation reservation
        WHERE reservation."ApartmentId" = NEW."ApartmentId"
          AND reservation."Status" IN ('PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN')
          AND COALESCE(reservation."RoomAssignedFrom", reservation."CheckInDate") <= NEW."EndDate"
          AND reservation."CheckOutDate" > NEW."StartDate"
    ) THEN
        RAISE EXCEPTION 'The apartment has a blocking reservation during this period.' USING ERRCODE = '23P01';
    END IF;
    RETURN NEW;
END $$;
