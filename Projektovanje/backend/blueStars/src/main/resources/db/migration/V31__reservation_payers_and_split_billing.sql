-- Split billing: several payers share one reservation bill. Each charge
-- category (accommodation, board, package, extras) belongs to one payer;
-- categories without an assignment go to the primary payer. Payments can be
-- attributed to a payer, which gives a balance per payer.
CREATE TABLE efikas.reservation_payer (
    "ReservationPayerId" serial PRIMARY KEY,
    "ReservationId" integer NOT NULL,
    "Name" varchar(120) NOT NULL,
    "PayerType" varchar(16) NOT NULL,
    "TaxId" varchar(40),
    "Email" varchar(160),
    "Address" varchar(200),
    "IsPrimary" boolean NOT NULL DEFAULT false,
    "CreatedAt" timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_reservation_payer_reservation FOREIGN KEY ("ReservationId")
        REFERENCES efikas.reservation ("ReservationId") ON DELETE RESTRICT,
    CONSTRAINT reservation_payer_type_check CHECK ("PayerType" IN ('GUEST', 'COMPANY', 'AGENCY', 'OTHER'))
);

CREATE UNIQUE INDEX uq_reservation_payer_name ON efikas.reservation_payer ("ReservationId", lower("Name"));
CREATE UNIQUE INDEX uq_reservation_payer_primary ON efikas.reservation_payer ("ReservationId") WHERE "IsPrimary";

CREATE TABLE efikas.reservation_charge_assignment (
    "ReservationId" integer NOT NULL,
    "ChargeCategory" varchar(24) NOT NULL,
    "ReservationPayerId" integer NOT NULL,
    PRIMARY KEY ("ReservationId", "ChargeCategory"),
    CONSTRAINT fk_charge_assignment_reservation FOREIGN KEY ("ReservationId")
        REFERENCES efikas.reservation ("ReservationId") ON DELETE RESTRICT,
    CONSTRAINT fk_charge_assignment_payer FOREIGN KEY ("ReservationPayerId")
        REFERENCES efikas.reservation_payer ("ReservationPayerId") ON DELETE CASCADE,
    CONSTRAINT charge_assignment_category_check CHECK (
        "ChargeCategory" IN ('ACCOMMODATION', 'BOARD', 'PACKAGE', 'EXTRAS')
    )
);

ALTER TABLE efikas.payment
    ADD COLUMN "ReservationPayerId" integer,
    ADD CONSTRAINT fk_payment_reservation_payer FOREIGN KEY ("ReservationPayerId")
        REFERENCES efikas.reservation_payer ("ReservationPayerId") ON DELETE RESTRICT;

-- The demo receipt keeps the payer split that was valid when it was issued.
ALTER TABLE efikas.demo_receipt ADD COLUMN "PayerSplit" text;

-- Payers and their charges are locked together with the payments once the demo receipt exists.
CREATE OR REPLACE FUNCTION efikas.guard_split_billing_after_receipt()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    target_reservation integer := COALESCE(NEW."ReservationId", OLD."ReservationId");
BEGIN
    IF EXISTS (SELECT 1 FROM efikas.demo_receipt receipt WHERE receipt."ReservationId" = target_reservation) THEN
        RAISE EXCEPTION 'Payers cannot change after a demo receipt is issued.' USING ERRCODE = '23514';
    END IF;
    RETURN COALESCE(NEW, OLD);
END $$;

CREATE TRIGGER trg_guard_reservation_payer_after_receipt
BEFORE INSERT OR UPDATE OR DELETE ON efikas.reservation_payer
FOR EACH ROW EXECUTE FUNCTION efikas.guard_split_billing_after_receipt();

CREATE TRIGGER trg_guard_charge_assignment_after_receipt
BEFORE INSERT OR UPDATE OR DELETE ON efikas.reservation_charge_assignment
FOR EACH ROW EXECUTE FUNCTION efikas.guard_split_billing_after_receipt();
