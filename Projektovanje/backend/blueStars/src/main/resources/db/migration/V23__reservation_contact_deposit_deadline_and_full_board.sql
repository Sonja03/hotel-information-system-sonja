ALTER TABLE efikas.reservation
    ADD COLUMN "BookingSource" varchar(24),
    ADD COLUMN "BookingHolder" varchar(120),
    ADD COLUMN "BookingPhone" varchar(40),
    ADD COLUMN "BookingEmail" varchar(160),
    ADD COLUMN "PayerName" varchar(120),
    ADD COLUMN "ExternalReference" varchar(80),
    ADD COLUMN "ExpectedArrival" time,
    ADD COLUMN "ExpectedDeparture" time,
    ADD COLUMN "SpecialRequests" varchar(300),
    ADD COLUMN "RateOverrideReason" varchar(150),
    ADD COLUMN "DepositDueAt" timestamptz;

UPDATE efikas.reservation
SET "DepositDueAt" = LEAST(
    NOW() + INTERVAL '24 hours',
    ("CheckInDate" + 1)::timestamp AT TIME ZONE 'Europe/Sarajevo'
)
WHERE "Status" = 'PENDING_DEPOSIT';

ALTER TABLE efikas.reservation
    DROP CONSTRAINT reservation_status_check,
    ADD CONSTRAINT reservation_status_check CHECK (
        "Status" IN ('DRAFT', 'PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'CANCELLED', 'EXPIRED', 'NO_SHOW')
    ),
    ADD CONSTRAINT reservation_deposit_deadline_check CHECK (
        "Status" <> 'PENDING_DEPOSIT' OR ("DepositDueAt" IS NOT NULL AND "DepositRequired" > 0)
    );

ALTER TABLE efikas.reservation_status_history
    DROP CONSTRAINT reservation_status_history_status_check,
    ADD CONSTRAINT reservation_status_history_status_check CHECK (
        "Status" IN ('DRAFT', 'PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'CANCELLED', 'EXPIRED', 'NO_SHOW')
    );

CREATE INDEX reservation_due_deposits ON efikas.reservation ("DepositDueAt")
    WHERE "Status" = 'PENDING_DEPOSIT';

CREATE UNIQUE INDEX reservation_unique_external_reference
    ON efikas.reservation ("BookingSource", lower("ExternalReference"))
    WHERE "ExternalReference" IS NOT NULL;

ALTER TABLE efikas.rate_plan
    DROP CONSTRAINT rate_plan_board_type_check,
    ADD CONSTRAINT rate_plan_board_type_check CHECK (
        "BoardType" IN ('ROOM_ONLY', 'BED_AND_BREAKFAST', 'HALF_BOARD', 'FULL_BOARD')
    );

INSERT INTO efikas.rate_plan ("Name", "BoardType", "BoardSupplementPerNight")
VALUES ('Puni pansion', 'FULL_BOARD', 65);

UPDATE efikas.stay_package SET "Description" = 'Jedna večera za dvije osobe i kasni odlazak do 14:00.'
WHERE "Name" = 'Vikend paket';
UPDATE efikas.stay_package SET "Description" = 'Jedan wellness ulaz za dvije osobe tokom boravka.'
WHERE "Name" = 'Spa paket';

CREATE OR REPLACE FUNCTION efikas.guard_deposit_deadline_on_payment()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    reservation_status text;
    due_at timestamptz;
BEGIN
    IF NEW."Type" = 'PAYMENT' OR NEW."Amount" > 0 THEN
        SELECT "Status", "DepositDueAt" INTO reservation_status, due_at
        FROM efikas.reservation WHERE "ReservationId" = NEW."ReservationId" FOR UPDATE;
        IF reservation_status = 'EXPIRED'
           OR (reservation_status = 'PENDING_DEPOSIT' AND due_at <= clock_timestamp()) THEN
            RAISE EXCEPTION 'Deposit deadline has passed.' USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER trg_guard_deposit_deadline_on_payment
BEFORE INSERT ON efikas.payment
FOR EACH ROW EXECUTE FUNCTION efikas.guard_deposit_deadline_on_payment();
