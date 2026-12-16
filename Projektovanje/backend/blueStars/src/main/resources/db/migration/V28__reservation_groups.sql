-- Group dossier with a temporary block of several rooms. While the group is
-- BLOCKED or NEEDS_REVIEW its rooms cannot be sold to anyone else. Confirming
-- the group creates one reservation per room in a single transaction.
CREATE TABLE efikas.reservation_group (
    "ReservationGroupId" serial PRIMARY KEY,
    "GroupCode" varchar(24) NOT NULL,
    "Name" varchar(120) NOT NULL,
    "ContactName" varchar(120) NOT NULL,
    "ContactPhone" varchar(40),
    "ContactEmail" varchar(160),
    "BookingSource" varchar(24) NOT NULL DEFAULT 'RECEPTION',
    "CheckInDate" date NOT NULL,
    "CheckOutDate" date NOT NULL,
    "Status" varchar(24) NOT NULL,
    "BlockExpiresAt" timestamptz,
    "Note" varchar(300),
    "ReviewReason" varchar(500),
    "CreatedBy" integer NOT NULL,
    "CreatedAt" timestamptz NOT NULL DEFAULT now(),
    "UpdatedAt" timestamptz NOT NULL DEFAULT now(),
    "Version" bigint NOT NULL DEFAULT 0,
    CONSTRAINT uq_reservation_group_code UNIQUE ("GroupCode"),
    CONSTRAINT fk_reservation_group_created_by FOREIGN KEY ("CreatedBy")
        REFERENCES efikas.app_user ("UserId") ON DELETE RESTRICT,
    CONSTRAINT reservation_group_period_check CHECK ("CheckInDate" < "CheckOutDate"),
    CONSTRAINT reservation_group_status_check CHECK (
        "Status" IN ('BLOCKED', 'NEEDS_REVIEW', 'CONFIRMED', 'RELEASED')
    ),
    CONSTRAINT reservation_group_block_deadline_check CHECK (
        "Status" NOT IN ('BLOCKED', 'NEEDS_REVIEW') OR "BlockExpiresAt" IS NOT NULL
    ),
    CONSTRAINT reservation_group_contact_check CHECK (
        "ContactPhone" IS NOT NULL OR "ContactEmail" IS NOT NULL
    )
);

CREATE INDEX idx_reservation_group_active_blocks
    ON efikas.reservation_group ("BlockExpiresAt")
    WHERE "Status" IN ('BLOCKED', 'NEEDS_REVIEW');

CREATE TABLE efikas.reservation_group_room (
    "ReservationGroupRoomId" serial PRIMARY KEY,
    "ReservationGroupId" integer NOT NULL,
    "ApartmentId" integer NOT NULL,
    "AdultCount" integer NOT NULL,
    "ChildCount" integer NOT NULL DEFAULT 0,
    "RatePlanId" integer NOT NULL,
    "StayPackageId" integer,
    "ReservationId" integer,
    CONSTRAINT fk_group_room_group FOREIGN KEY ("ReservationGroupId")
        REFERENCES efikas.reservation_group ("ReservationGroupId") ON DELETE CASCADE,
    CONSTRAINT fk_group_room_apartment FOREIGN KEY ("ApartmentId")
        REFERENCES efikas.apartment ("ApartmentId") ON DELETE RESTRICT,
    CONSTRAINT fk_group_room_rate_plan FOREIGN KEY ("RatePlanId")
        REFERENCES efikas.rate_plan ("RatePlanId") ON DELETE RESTRICT,
    CONSTRAINT fk_group_room_package FOREIGN KEY ("StayPackageId")
        REFERENCES efikas.stay_package ("StayPackageId") ON DELETE RESTRICT,
    CONSTRAINT fk_group_room_reservation FOREIGN KEY ("ReservationId")
        REFERENCES efikas.reservation ("ReservationId") ON DELETE RESTRICT,
    CONSTRAINT uq_group_room_apartment UNIQUE ("ReservationGroupId", "ApartmentId"),
    CONSTRAINT group_room_adult_check CHECK ("AdultCount" > 0),
    CONSTRAINT group_room_child_check CHECK ("ChildCount" >= 0)
);

CREATE INDEX idx_reservation_group_room_apartment ON efikas.reservation_group_room ("ApartmentId");

ALTER TABLE efikas.reservation
    ADD COLUMN "ReservationGroupId" integer,
    ADD CONSTRAINT fk_reservation_group FOREIGN KEY ("ReservationGroupId")
        REFERENCES efikas.reservation_group ("ReservationGroupId") ON DELETE RESTRICT;

CREATE INDEX idx_reservation_group ON efikas.reservation ("ReservationGroupId")
    WHERE "ReservationGroupId" IS NOT NULL;

-- A blocked room cannot receive a reservation from outside its group.
CREATE OR REPLACE FUNCTION efikas.guard_reservation_group_block()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    from_date date := COALESCE(NEW."RoomAssignedFrom", NEW."CheckInDate");
BEGIN
    IF NEW."Status" NOT IN ('PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN') THEN
        RETURN NEW;
    END IF;
    PERFORM pg_advisory_xact_lock(903, NEW."ApartmentId");
    IF EXISTS (
        SELECT 1
        FROM efikas.reservation_group_room room
        JOIN efikas.reservation_group grp ON grp."ReservationGroupId" = room."ReservationGroupId"
        WHERE room."ApartmentId" = NEW."ApartmentId"
          AND grp."Status" IN ('BLOCKED', 'NEEDS_REVIEW')
          AND grp."ReservationGroupId" IS DISTINCT FROM NEW."ReservationGroupId"
          AND grp."CheckInDate" < NEW."CheckOutDate"
          AND grp."CheckOutDate" > from_date
    ) THEN
        RAISE EXCEPTION 'The apartment is blocked for a group during this period.' USING ERRCODE = '23P01';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_guard_reservation_group_block
BEFORE INSERT OR UPDATE OF "ApartmentId", "CheckInDate", "CheckOutDate", "Status", "RoomAssignedFrom"
ON efikas.reservation FOR EACH ROW EXECUTE FUNCTION efikas.guard_reservation_group_block();

-- A room can be added to a block only when no reservation or other block holds it.
CREATE OR REPLACE FUNCTION efikas.guard_reservation_group_room()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    group_in date;
    group_out date;
    group_status varchar(24);
BEGIN
    IF TG_OP = 'UPDATE' AND NEW."ApartmentId" = OLD."ApartmentId" THEN
        RETURN NEW;
    END IF;
    SELECT "CheckInDate", "CheckOutDate", "Status" INTO group_in, group_out, group_status
    FROM efikas.reservation_group WHERE "ReservationGroupId" = NEW."ReservationGroupId";
    IF group_status NOT IN ('BLOCKED', 'NEEDS_REVIEW') THEN
        RAISE EXCEPTION 'Rooms can change only while the group block is open.' USING ERRCODE = '23514';
    END IF;
    PERFORM pg_advisory_xact_lock(903, NEW."ApartmentId");
    IF EXISTS (
        SELECT 1 FROM efikas.reservation reservation
        WHERE reservation."ApartmentId" = NEW."ApartmentId"
          AND reservation."Status" IN ('PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN')
          AND COALESCE(reservation."RoomAssignedFrom", reservation."CheckInDate") < group_out
          AND reservation."CheckOutDate" > group_in
    ) THEN
        RAISE EXCEPTION 'The apartment already has a blocking reservation for this period.' USING ERRCODE = '23P01';
    END IF;
    IF EXISTS (
        SELECT 1
        FROM efikas.reservation_group_room other
        JOIN efikas.reservation_group grp ON grp."ReservationGroupId" = other."ReservationGroupId"
        WHERE other."ApartmentId" = NEW."ApartmentId"
          AND other."ReservationGroupId" <> NEW."ReservationGroupId"
          AND grp."Status" IN ('BLOCKED', 'NEEDS_REVIEW')
          AND grp."CheckInDate" < group_out
          AND grp."CheckOutDate" > group_in
    ) THEN
        RAISE EXCEPTION 'The apartment is already blocked for another group.' USING ERRCODE = '23P01';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_guard_reservation_group_room
BEFORE INSERT OR UPDATE OF "ApartmentId" ON efikas.reservation_group_room
FOR EACH ROW EXECUTE FUNCTION efikas.guard_reservation_group_room();
