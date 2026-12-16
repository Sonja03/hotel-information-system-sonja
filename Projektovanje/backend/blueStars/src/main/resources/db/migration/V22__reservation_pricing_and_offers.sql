ALTER TABLE efikas.reservation
    DROP CONSTRAINT IF EXISTS reservation_status_check,
    ADD COLUMN "ConfirmationCode" varchar(24),
    ADD COLUMN "AdultCount" integer NOT NULL DEFAULT 1,
    ADD COLUMN "ChildCount" integer NOT NULL DEFAULT 0,
    ADD COLUMN "RatePlanName" varchar(80) NOT NULL DEFAULT 'Standardna tarifa',
    ADD COLUMN "BoardType" varchar(32) NOT NULL DEFAULT 'ROOM_ONLY',
    ADD COLUMN "BoardSupplementPerNight" numeric(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN "PackageName" varchar(80),
    ADD COLUMN "PackagePrice" numeric(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN "PromotionCode" varchar(40),
    ADD COLUMN "PromotionDiscount" numeric(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN "VoucherCode" varchar(40),
    ADD COLUMN "VoucherAmount" numeric(12, 2) NOT NULL DEFAULT 0,
    ADD COLUMN "DepositRequired" numeric(12, 2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT reservation_adult_count_check CHECK ("AdultCount" > 0),
    ADD CONSTRAINT reservation_child_count_check CHECK ("ChildCount" >= 0),
    ADD CONSTRAINT reservation_board_supplement_check CHECK ("BoardSupplementPerNight" >= 0),
    ADD CONSTRAINT reservation_package_price_check CHECK ("PackagePrice" >= 0),
    ADD CONSTRAINT reservation_promotion_discount_check CHECK ("PromotionDiscount" >= 0),
    ADD CONSTRAINT reservation_voucher_amount_check CHECK ("VoucherAmount" >= 0),
    ADD CONSTRAINT reservation_deposit_required_check CHECK ("DepositRequired" >= 0),
    ADD CONSTRAINT reservation_status_check CHECK (
        "Status" IN ('DRAFT', 'PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'CANCELLED', 'NO_SHOW')
    );

UPDATE efikas.reservation
SET "ConfirmationCode" = 'R' || lpad("ReservationId"::text, 8, '0');

ALTER TABLE efikas.reservation
    ALTER COLUMN "ConfirmationCode" SET NOT NULL,
    ADD CONSTRAINT uq_reservation_confirmation_code UNIQUE ("ConfirmationCode");

ALTER TABLE efikas.reservation_status_history
    DROP CONSTRAINT IF EXISTS reservation_status_history_status_check,
    ADD CONSTRAINT reservation_status_history_status_check CHECK (
        "Status" IN ('DRAFT', 'PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN', 'CHECKED_OUT', 'CANCELLED', 'NO_SHOW')
    );

CREATE TABLE efikas.rate_plan (
    "RatePlanId" serial PRIMARY KEY,
    "Name" varchar(80) NOT NULL,
    "BoardType" varchar(32) NOT NULL,
    "BoardSupplementPerNight" numeric(12, 2) NOT NULL DEFAULT 0,
    "Active" boolean NOT NULL DEFAULT true,
    CONSTRAINT uq_rate_plan_name UNIQUE ("Name"),
    CONSTRAINT rate_plan_board_type_check CHECK ("BoardType" IN ('ROOM_ONLY', 'BED_AND_BREAKFAST', 'HALF_BOARD')),
    CONSTRAINT rate_plan_supplement_check CHECK ("BoardSupplementPerNight" >= 0)
);

CREATE TABLE efikas.stay_package (
    "StayPackageId" serial PRIMARY KEY,
    "Name" varchar(80) NOT NULL,
    "Description" varchar(300),
    "Price" numeric(12, 2) NOT NULL,
    "Active" boolean NOT NULL DEFAULT true,
    CONSTRAINT uq_stay_package_name UNIQUE ("Name"),
    CONSTRAINT stay_package_price_check CHECK ("Price" >= 0)
);

CREATE TABLE efikas.extra_service (
    "ExtraServiceId" serial PRIMARY KEY,
    "Name" varchar(80) NOT NULL,
    "Description" varchar(300),
    "Price" numeric(12, 2) NOT NULL,
    "PricingUnit" varchar(24) NOT NULL,
    "Active" boolean NOT NULL DEFAULT true,
    CONSTRAINT uq_extra_service_name UNIQUE ("Name"),
    CONSTRAINT extra_service_price_check CHECK ("Price" >= 0),
    CONSTRAINT extra_service_pricing_unit_check CHECK ("PricingUnit" IN ('PER_STAY', 'PER_NIGHT'))
);

CREATE TABLE efikas.promotion (
    "PromotionId" serial PRIMARY KEY,
    "Code" varchar(40) NOT NULL,
    "DiscountType" varchar(16) NOT NULL,
    "Value" numeric(12, 2) NOT NULL,
    "Active" boolean NOT NULL DEFAULT true,
    CONSTRAINT uq_promotion_code UNIQUE ("Code"),
    CONSTRAINT promotion_discount_type_check CHECK ("DiscountType" IN ('PERCENT', 'FIXED')),
    CONSTRAINT promotion_value_check CHECK (
        ("DiscountType" = 'PERCENT' AND "Value" > 0 AND "Value" <= 100)
        OR ("DiscountType" = 'FIXED' AND "Value" > 0)
    )
);

CREATE TABLE efikas.voucher (
    "VoucherId" serial PRIMARY KEY,
    "Code" varchar(40) NOT NULL,
    "Amount" numeric(12, 2) NOT NULL,
    "Active" boolean NOT NULL DEFAULT true,
    "RedeemedReservationId" integer,
    CONSTRAINT uq_voucher_code UNIQUE ("Code"),
    CONSTRAINT voucher_amount_check CHECK ("Amount" > 0),
    CONSTRAINT fk_voucher_redeemed_reservation FOREIGN KEY ("RedeemedReservationId")
        REFERENCES efikas.reservation ("ReservationId") ON DELETE RESTRICT
);

CREATE TABLE efikas.reservation_extra_service (
    "ReservationExtraServiceId" bigserial PRIMARY KEY,
    "ReservationId" integer NOT NULL,
    "ExtraServiceId" integer,
    "ServiceName" varchar(80) NOT NULL,
    "PricingUnit" varchar(24) NOT NULL,
    "UnitPrice" numeric(12, 2) NOT NULL,
    "Quantity" integer NOT NULL,
    CONSTRAINT fk_reservation_extra_service_reservation FOREIGN KEY ("ReservationId")
        REFERENCES efikas.reservation ("ReservationId") ON DELETE RESTRICT,
    CONSTRAINT fk_reservation_extra_service_catalog FOREIGN KEY ("ExtraServiceId")
        REFERENCES efikas.extra_service ("ExtraServiceId") ON DELETE RESTRICT,
    CONSTRAINT reservation_extra_service_unit_check CHECK ("PricingUnit" IN ('PER_STAY', 'PER_NIGHT')),
    CONSTRAINT reservation_extra_service_price_check CHECK ("UnitPrice" >= 0),
    CONSTRAINT reservation_extra_service_quantity_check CHECK ("Quantity" > 0)
);

CREATE INDEX idx_reservation_extra_service_reservation
    ON efikas.reservation_extra_service ("ReservationId");

INSERT INTO efikas.rate_plan ("Name", "BoardType", "BoardSupplementPerNight") VALUES
    ('Samo noćenje', 'ROOM_ONLY', 0),
    ('Noćenje s doručkom', 'BED_AND_BREAKFAST', 15),
    ('Polupansion', 'HALF_BOARD', 40);

INSERT INTO efikas.stay_package ("Name", "Description", "Price") VALUES
    ('Vikend paket', 'Dodatni sadržaji za vikend boravak.', 60),
    ('Spa paket', 'Wellness paket za dvije osobe.', 90);

INSERT INTO efikas.extra_service ("Name", "Description", "Price", "PricingUnit") VALUES
    ('Parking', 'Hotelsko parking mjesto.', 10, 'PER_NIGHT'),
    ('Pomoćni krevet', 'Pomoćni krevet u sobi.', 20, 'PER_NIGHT'),
    ('Kasni check-out', 'Odjava nakon redovnog vremena.', 30, 'PER_STAY');

CREATE OR REPLACE FUNCTION efikas.guard_reservation_availability()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    PERFORM pg_advisory_xact_lock(903, NEW."ApartmentId");

    IF TG_OP = 'UPDATE' AND NEW."ApartmentId" <> OLD."ApartmentId" THEN
        RAISE EXCEPTION 'A reservation apartment cannot be changed.' USING ERRCODE = '23514';
    END IF;

    IF NEW."Status" IN ('PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN') THEN
        IF EXISTS (
            SELECT 1 FROM efikas.reservation existing
            WHERE existing."ApartmentId" = NEW."ApartmentId"
              AND existing."ReservationId" <> COALESCE(NEW."ReservationId", -1)
              AND existing."Status" IN ('PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN')
              AND existing."CheckInDate" < NEW."CheckOutDate"
              AND existing."CheckOutDate" > NEW."CheckInDate"
        ) THEN
            RAISE EXCEPTION 'The apartment already has a blocking reservation for this period.' USING ERRCODE = '23P01';
        END IF;
        IF EXISTS (
            SELECT 1 FROM efikas.apartment_unavailability period
            WHERE period."ApartmentId" = NEW."ApartmentId"
              AND period."StartDate" < NEW."CheckOutDate"
              AND period."EndDate" >= NEW."CheckInDate"
        ) THEN
            RAISE EXCEPTION 'The apartment is out of order during this period.' USING ERRCODE = '23P01';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION efikas.guard_apartment_unavailability()
RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    PERFORM pg_advisory_xact_lock(903, NEW."ApartmentId");

    IF EXISTS (
        SELECT 1
        FROM efikas.apartment_unavailability existing
        WHERE existing."ApartmentId" = NEW."ApartmentId"
          AND existing."ApartmentUnavailabilityId" <> COALESCE(NEW."ApartmentUnavailabilityId", -1)
          AND existing."StartDate" <= NEW."EndDate"
          AND existing."EndDate" >= NEW."StartDate"
    ) THEN
        RAISE EXCEPTION 'The apartment already has an overlapping unavailability period.' USING ERRCODE = '23P01';
    END IF;

    IF EXISTS (
        SELECT 1
        FROM efikas.reservation reservation
        WHERE reservation."ApartmentId" = NEW."ApartmentId"
          AND reservation."Status" IN ('PENDING_DEPOSIT', 'CONFIRMED', 'CHECKED_IN')
          AND reservation."CheckInDate" <= NEW."EndDate"
          AND reservation."CheckOutDate" > NEW."StartDate"
    ) THEN
        RAISE EXCEPTION 'The apartment has a blocking reservation during this period.' USING ERRCODE = '23P01';
    END IF;

    RETURN NEW;
END;
$$;

-- The payment ledger and demo receipt must use the same snapshot-based amount
-- as the application. Otherwise a direct database write could ignore board,
-- packages, extras and discounts.
CREATE OR REPLACE FUNCTION efikas.reservation_total_due(p_reservation_id integer)
RETURNS numeric(12, 2)
LANGUAGE sql
STABLE
AS $$
    SELECT ROUND(GREATEST(0,
        reservation."NightlyRate" * (reservation."CheckOutDate" - reservation."CheckInDate")
        + reservation."BoardSupplementPerNight" * (reservation."CheckOutDate" - reservation."CheckInDate")
        + reservation."PackagePrice"
        + COALESCE((
            SELECT SUM(extra."UnitPrice" * extra."Quantity" * CASE
                WHEN extra."PricingUnit" = 'PER_NIGHT'
                    THEN reservation."CheckOutDate" - reservation."CheckInDate"
                ELSE 1
            END)
            FROM efikas.reservation_extra_service extra
            WHERE extra."ReservationId" = reservation."ReservationId"
        ), 0)
        - reservation."PromotionDiscount"
        - reservation."VoucherAmount"
    ), 2)
    FROM efikas.reservation reservation
    WHERE reservation."ReservationId" = p_reservation_id;
$$;

ALTER TABLE efikas.demo_receipt
    DROP CONSTRAINT IF EXISTS demo_receipt_amount_check,
    ADD CONSTRAINT demo_receipt_amount_check CHECK (
        "NightlyRate" >= 0 AND "TotalAmount" >= 0 AND "VatAmount" = 0
    );

CREATE OR REPLACE FUNCTION efikas.guard_demo_receipt_insert()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    reservation_status varchar(32);
    reservation_total numeric(12, 2);
    net_paid numeric(12, 2);
    issuer_role varchar(32);
    issuer_active boolean;
BEGIN
    SELECT reservation."Status", efikas.reservation_total_due(reservation."ReservationId")
    INTO reservation_status, reservation_total
    FROM efikas.reservation reservation
    WHERE reservation."ReservationId" = NEW."ReservationId"
    FOR UPDATE;

    IF reservation_status <> 'CHECKED_OUT' THEN
        RAISE EXCEPTION 'A demo receipt requires a checked-out reservation.' USING ERRCODE = '23514';
    END IF;

    SELECT COALESCE(SUM(payment."Amount"), 0)
    INTO net_paid
    FROM efikas.payment payment
    WHERE payment."ReservationId" = NEW."ReservationId";

    IF net_paid <> reservation_total OR NEW."TotalAmount" <> reservation_total THEN
        RAISE EXCEPTION 'A demo receipt requires an exactly paid reservation total.' USING ERRCODE = '23514';
    END IF;

    SELECT app_user."Role", app_user."Active"
    INTO issuer_role, issuer_active
    FROM efikas.app_user app_user
    WHERE app_user."UserId" = NEW."IssuedBy";

    IF issuer_role <> 'AGENT' OR NOT issuer_active THEN
        RAISE EXCEPTION 'A demo receipt must be issued by an active agent.' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION efikas.guard_payment_insert()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    reservation_status varchar(32);
    total_due numeric(12, 2);
    net_before numeric(12, 2);
    net_after numeric(12, 2);
    target_type varchar(24);
    target_reservation_id integer;
    target_effective numeric(12, 2);
BEGIN
    IF EXISTS (SELECT 1 FROM efikas.demo_receipt receipt
               WHERE receipt."ReservationId" = NEW."ReservationId") THEN
        RAISE EXCEPTION 'Payments cannot change after a demo receipt is issued.' USING ERRCODE = '23514';
    END IF;

    SELECT reservation."Status", efikas.reservation_total_due(reservation."ReservationId")
    INTO reservation_status, total_due
    FROM efikas.reservation reservation
    WHERE reservation."ReservationId" = NEW."ReservationId"
    FOR UPDATE;

    IF reservation_status IS NULL THEN
        RAISE EXCEPTION 'Reservation not found for payment.' USING ERRCODE = '23503';
    END IF;

    IF NEW."Type" = 'PAYMENT' THEN
        IF NEW."Amount" <= 0 OR NEW."ReferencedPaymentId" IS NOT NULL THEN
            RAISE EXCEPTION 'A payment must be positive and cannot reference another entry.' USING ERRCODE = '23514';
        END IF;
        IF reservation_status IN ('CANCELLED', 'NO_SHOW') THEN
            RAISE EXCEPTION 'A cancelled or no-show reservation cannot receive a new payment.' USING ERRCODE = '23514';
        END IF;
    ELSE
        SELECT payment."Type", payment."ReservationId", payment."Amount" + COALESCE((
            SELECT SUM(correction."Amount") FROM efikas.payment correction
            WHERE correction."ReferencedPaymentId" = payment."PaymentId"
              AND correction."Type" = 'CORRECTION'
        ), 0)
        INTO target_type, target_reservation_id, target_effective
        FROM efikas.payment payment
        WHERE payment."PaymentId" = NEW."ReferencedPaymentId"
        FOR UPDATE;

        IF target_type IS NULL OR target_reservation_id <> NEW."ReservationId" OR target_type <> 'PAYMENT' THEN
            RAISE EXCEPTION 'A correction or reversal must reference a payment from the same reservation.' USING ERRCODE = '23514';
        END IF;
        IF EXISTS (SELECT 1 FROM efikas.payment reversal
                   WHERE reversal."ReferencedPaymentId" = NEW."ReferencedPaymentId"
                     AND reversal."Type" = 'REVERSAL') THEN
            RAISE EXCEPTION 'A reversed payment cannot be changed again.' USING ERRCODE = '23514';
        END IF;
        IF NEW."Type" = 'CORRECTION' THEN
            IF target_effective + NEW."Amount" < 0 THEN
                RAISE EXCEPTION 'A correction cannot make the referenced payment negative.' USING ERRCODE = '23514';
            END IF;
        ELSIF NEW."Type" = 'REVERSAL' THEN
            IF target_effective <= 0 OR NEW."Amount" <> -target_effective THEN
                RAISE EXCEPTION 'A reversal must exactly negate the remaining payment effect.' USING ERRCODE = '23514';
            END IF;
        ELSE
            RAISE EXCEPTION 'Unsupported payment entry type.' USING ERRCODE = '23514';
        END IF;
    END IF;

    SELECT COALESCE(SUM(payment."Amount"), 0)
    INTO net_before FROM efikas.payment payment
    WHERE payment."ReservationId" = NEW."ReservationId";

    net_after := net_before + NEW."Amount";
    IF net_after < 0 THEN
        RAISE EXCEPTION 'Net payments cannot be negative.' USING ERRCODE = '23514';
    END IF;
    IF net_after > total_due THEN
        RAISE EXCEPTION 'Net payments cannot exceed the reservation total.' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION efikas.guard_reservation_total_against_payments()
RETURNS trigger
LANGUAGE plpgsql
AS $$
DECLARE
    net_paid numeric(12, 2);
    new_total numeric(12, 2);
BEGIN
    IF NEW."CheckInDate" = OLD."CheckInDate"
            AND NEW."CheckOutDate" = OLD."CheckOutDate"
            AND NEW."NightlyRate" = OLD."NightlyRate" THEN
        RETURN NEW;
    END IF;

    SELECT COALESCE(SUM(payment."Amount"), 0)
    INTO net_paid
    FROM efikas.payment payment
    WHERE payment."ReservationId" = NEW."ReservationId";

    new_total := ROUND(GREATEST(0,
        NEW."NightlyRate" * (NEW."CheckOutDate" - NEW."CheckInDate")
        + NEW."BoardSupplementPerNight" * (NEW."CheckOutDate" - NEW."CheckInDate")
        + NEW."PackagePrice"
        + COALESCE((
            SELECT SUM(extra."UnitPrice" * extra."Quantity" * CASE
                WHEN extra."PricingUnit" = 'PER_NIGHT' THEN NEW."CheckOutDate" - NEW."CheckInDate"
                ELSE 1
            END)
            FROM efikas.reservation_extra_service extra
            WHERE extra."ReservationId" = NEW."ReservationId"
        ), 0)
        - NEW."PromotionDiscount"
        - NEW."VoucherAmount"
    ), 2);

    IF net_paid > new_total THEN
        RAISE EXCEPTION 'Reservation total cannot be reduced below net payments.' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$;
