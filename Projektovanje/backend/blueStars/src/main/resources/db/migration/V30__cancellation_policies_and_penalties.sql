-- Cancellation and no-show rules. The terms valid when a reservation is made
-- are copied onto it, so a later catalogue change cannot alter what the guest
-- agreed to. The penalty is fixed when the reservation is cancelled or marked
-- as a no-show.
CREATE TABLE efikas.cancellation_policy (
    "CancellationPolicyId" serial PRIMARY KEY,
    "Name" varchar(80) NOT NULL,
    "Description" varchar(300),
    "FreeCancellationDays" integer NOT NULL,
    "LateCancellationPercent" numeric(5, 2) NOT NULL,
    "NoShowPercent" numeric(5, 2) NOT NULL,
    "NonRefundable" boolean NOT NULL DEFAULT false,
    "IsDefault" boolean NOT NULL DEFAULT false,
    "Active" boolean NOT NULL DEFAULT true,
    CONSTRAINT uq_cancellation_policy_name UNIQUE ("Name"),
    CONSTRAINT cancellation_policy_days_check CHECK ("FreeCancellationDays" >= 0),
    CONSTRAINT cancellation_policy_late_check CHECK ("LateCancellationPercent" BETWEEN 0 AND 100),
    CONSTRAINT cancellation_policy_no_show_check CHECK ("NoShowPercent" BETWEEN 0 AND 100),
    CONSTRAINT cancellation_policy_default_active_check CHECK (NOT "IsDefault" OR "Active")
);

CREATE UNIQUE INDEX uq_cancellation_policy_default ON efikas.cancellation_policy ("IsDefault") WHERE "IsDefault";

-- Demo terms modelled on a typical city/resort hotel; amounts are not taken from any real tariff.
INSERT INTO efikas.cancellation_policy
    ("Name", "Description", "FreeCancellationDays", "LateCancellationPercent", "NoShowPercent", "NonRefundable", "IsDefault")
VALUES
    ('Standardni uslovi', 'Besplatno otkazivanje do 3 dana prije dolaska.', 3, 50, 100, false, true),
    ('Nepovratna tarifa', 'Povoljnija cijena bez besplatnog otkazivanja.', 0, 100, 100, true, false);

ALTER TABLE efikas.rate_plan
    ADD COLUMN "CancellationPolicyId" integer,
    ADD CONSTRAINT fk_rate_plan_cancellation_policy FOREIGN KEY ("CancellationPolicyId")
        REFERENCES efikas.cancellation_policy ("CancellationPolicyId") ON DELETE RESTRICT;

ALTER TABLE efikas.reservation
    ADD COLUMN "CancellationPolicyName" varchar(80),
    ADD COLUMN "FreeCancellationDays" integer,
    ADD COLUMN "LateCancellationPercent" numeric(5, 2),
    ADD COLUMN "NoShowPercent" numeric(5, 2),
    ADD COLUMN "NonRefundable" boolean,
    ADD COLUMN "PenaltyAmount" numeric(12, 2),
    ADD COLUMN "PenaltyPercent" numeric(5, 2),
    ADD COLUMN "ClosedAt" timestamptz,
    ADD CONSTRAINT reservation_penalty_check CHECK ("PenaltyAmount" IS NULL OR "PenaltyAmount" >= 0),
    ADD CONSTRAINT reservation_penalty_terms_check CHECK (
        "CancellationPolicyName" IS NULL OR (
            "FreeCancellationDays" IS NOT NULL AND "LateCancellationPercent" IS NOT NULL
            AND "NoShowPercent" IS NOT NULL AND "NonRefundable" IS NOT NULL
        )
    );

-- Payments on a closed reservation: a cancelled or no-show reservation may
-- still receive money, but only up to the penalty the hotel keeps.
CREATE OR REPLACE FUNCTION efikas.guard_payment_insert()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    reservation_status varchar(32);
    total_due numeric(12, 2);
    penalty numeric(12, 2);
    net_after numeric(12, 2);
    original_effect numeric(12, 2);
BEGIN
    SELECT reservation."Status", efikas.reservation_total_due(reservation."ReservationId"),
           COALESCE(reservation."PenaltyAmount", 0)
    INTO reservation_status, total_due, penalty
    FROM efikas.reservation reservation
    WHERE reservation."ReservationId" = NEW."ReservationId"
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Reservation not found for payment.' USING ERRCODE = '23503';
    END IF;
    IF EXISTS (SELECT 1 FROM efikas.demo_receipt receipt
               WHERE receipt."ReservationId" = NEW."ReservationId") THEN
        RAISE EXCEPTION 'Payments cannot change after a demo receipt is issued.' USING ERRCODE = '23514';
    END IF;

    SELECT COALESCE(SUM(payment."Amount"), 0) + NEW."Amount"
    INTO net_after FROM efikas.payment payment
    WHERE payment."ReservationId" = NEW."ReservationId";

    IF NEW."Amount" > 0 AND reservation_status = 'EXPIRED' THEN
        RAISE EXCEPTION 'A closed reservation cannot receive a payment.' USING ERRCODE = '23514';
    END IF;
    IF NEW."Amount" > 0 AND reservation_status IN ('CANCELLED', 'NO_SHOW')
            AND (NEW."Type" <> 'PAYMENT' OR net_after > penalty) THEN
        RAISE EXCEPTION 'A closed reservation can receive only the unpaid penalty.' USING ERRCODE = '23514';
    END IF;

    IF NEW."Type" = 'PAYMENT' THEN
        IF NEW."Amount" <= 0 OR NEW."ReferencedPaymentId" IS NOT NULL THEN
            RAISE EXCEPTION 'A payment must be positive and cannot reference another entry.' USING ERRCODE = '23514';
        END IF;
    ELSE
        SELECT original."Amount" + COALESCE((
            SELECT SUM(entry."Amount") FROM efikas.payment entry
            WHERE entry."ReferencedPaymentId" = original."PaymentId"
              AND entry."Type" IN ('CORRECTION', 'REFUND')
        ), 0)
        INTO original_effect
        FROM efikas.payment original
        WHERE original."PaymentId" = NEW."ReferencedPaymentId"
          AND original."ReservationId" = NEW."ReservationId"
          AND original."Type" = 'PAYMENT';

        IF NOT FOUND THEN
            RAISE EXCEPTION 'The adjustment must reference an original payment from the same reservation.' USING ERRCODE = '23514';
        END IF;
        IF EXISTS (SELECT 1 FROM efikas.payment reversal
                   WHERE reversal."ReferencedPaymentId" = NEW."ReferencedPaymentId"
                     AND reversal."Type" = 'REVERSAL') THEN
            RAISE EXCEPTION 'A reversed payment cannot be changed again.' USING ERRCODE = '23514';
        END IF;
        IF NEW."Type" = 'REVERSAL' AND (original_effect <= 0 OR NEW."Amount" <> -original_effect) THEN
            RAISE EXCEPTION 'A reversal must exactly negate the remaining payment effect.' USING ERRCODE = '23514';
        END IF;
        IF NEW."Type" = 'REFUND' AND NEW."Amount" >= 0 THEN
            RAISE EXCEPTION 'A refund must reduce the payment amount.' USING ERRCODE = '23514';
        END IF;
        IF original_effect + NEW."Amount" < 0 THEN
            RAISE EXCEPTION 'An adjustment cannot make the referenced payment negative.' USING ERRCODE = '23514';
        END IF;
    END IF;

    IF net_after < 0 THEN
        RAISE EXCEPTION 'Net payments cannot be negative.' USING ERRCODE = '23514';
    END IF;
    IF net_after > total_due THEN
        RAISE EXCEPTION 'Net payments cannot exceed the reservation total.' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;
