ALTER TABLE efikas.payment
    ADD COLUMN "Method" varchar(24),
    ADD CONSTRAINT payment_method_check CHECK ("Method" IN ('CASH', 'CARD', 'BANK_TRANSFER', 'OTHER')),
    DROP CONSTRAINT payment_type_check,
    ADD CONSTRAINT payment_type_check CHECK ("Type" IN ('PAYMENT', 'CORRECTION', 'REVERSAL', 'REFUND'));

CREATE OR REPLACE FUNCTION efikas.guard_payment_insert()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    reservation_status varchar(32);
    total_due numeric(12, 2);
    net_after numeric(12, 2);
    original_effect numeric(12, 2);
BEGIN
    SELECT reservation."Status", efikas.reservation_total_due(reservation."ReservationId")
    INTO reservation_status, total_due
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
    IF NEW."Amount" > 0 AND reservation_status IN ('CANCELLED', 'NO_SHOW', 'EXPIRED') THEN
        RAISE EXCEPTION 'A closed reservation cannot receive a payment.' USING ERRCODE = '23514';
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

    SELECT COALESCE(SUM(payment."Amount"), 0) + NEW."Amount"
    INTO net_after FROM efikas.payment payment
    WHERE payment."ReservationId" = NEW."ReservationId";
    IF net_after < 0 THEN
        RAISE EXCEPTION 'Net payments cannot be negative.' USING ERRCODE = '23514';
    END IF;
    IF net_after > total_due THEN
        RAISE EXCEPTION 'Net payments cannot exceed the reservation total.' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;
