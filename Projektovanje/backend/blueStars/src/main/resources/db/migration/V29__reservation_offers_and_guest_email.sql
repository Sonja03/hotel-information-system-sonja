-- Saved offers: reception can keep several priced options for one inquiry,
-- send them to the guest, and later convert the accepted option into a
-- reservation. An offer never blocks a room; price and availability are
-- checked again when the guest accepts.
CREATE TABLE efikas.reservation_offer (
    "ReservationOfferId" serial PRIMARY KEY,
    "OfferCode" varchar(24) NOT NULL,
    "Status" varchar(16) NOT NULL,
    "GuestName" varchar(120) NOT NULL,
    "GuestEmail" varchar(160),
    "GuestPhone" varchar(40),
    "BookingSource" varchar(24) NOT NULL DEFAULT 'RECEPTION',
    "ValidUntil" timestamptz NOT NULL,
    "Note" varchar(300),
    "CloseReason" varchar(300),
    "AcceptedOptionId" integer,
    "ReservationId" integer,
    "CreatedBy" integer NOT NULL,
    "CreatedAt" timestamptz NOT NULL DEFAULT now(),
    "UpdatedAt" timestamptz NOT NULL DEFAULT now(),
    "Version" bigint NOT NULL DEFAULT 0,
    CONSTRAINT uq_reservation_offer_code UNIQUE ("OfferCode"),
    CONSTRAINT uq_reservation_offer_reservation UNIQUE ("ReservationId"),
    CONSTRAINT fk_reservation_offer_reservation FOREIGN KEY ("ReservationId")
        REFERENCES efikas.reservation ("ReservationId") ON DELETE RESTRICT,
    CONSTRAINT fk_reservation_offer_created_by FOREIGN KEY ("CreatedBy")
        REFERENCES efikas.app_user ("UserId") ON DELETE RESTRICT,
    CONSTRAINT reservation_offer_status_check CHECK (
        "Status" IN ('DRAFT', 'SENT', 'ACCEPTED', 'DECLINED', 'EXPIRED')
    ),
    CONSTRAINT reservation_offer_contact_check CHECK ("GuestEmail" IS NOT NULL OR "GuestPhone" IS NOT NULL),
    CONSTRAINT reservation_offer_accepted_check CHECK (
        ("Status" = 'ACCEPTED') = ("ReservationId" IS NOT NULL AND "AcceptedOptionId" IS NOT NULL)
    )
);

CREATE INDEX idx_reservation_offer_open ON efikas.reservation_offer ("ValidUntil")
    WHERE "Status" IN ('DRAFT', 'SENT');

CREATE TABLE efikas.reservation_offer_option (
    "ReservationOfferOptionId" serial PRIMARY KEY,
    "ReservationOfferId" integer NOT NULL,
    "OptionNumber" integer NOT NULL,
    "Label" varchar(80),
    "ApartmentId" integer NOT NULL,
    "CheckInDate" date NOT NULL,
    "CheckOutDate" date NOT NULL,
    "AdultCount" integer NOT NULL,
    "ChildCount" integer NOT NULL,
    "BookingRequest" text NOT NULL,
    "PricingSnapshot" text NOT NULL,
    "QuotedTotal" numeric(12, 2) NOT NULL,
    "QuotedDeposit" numeric(12, 2) NOT NULL DEFAULT 0,
    "CreatedAt" timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_offer_option_offer FOREIGN KEY ("ReservationOfferId")
        REFERENCES efikas.reservation_offer ("ReservationOfferId") ON DELETE CASCADE,
    CONSTRAINT fk_offer_option_apartment FOREIGN KEY ("ApartmentId")
        REFERENCES efikas.apartment ("ApartmentId") ON DELETE RESTRICT,
    CONSTRAINT uq_offer_option_number UNIQUE ("ReservationOfferId", "OptionNumber"),
    CONSTRAINT offer_option_period_check CHECK ("CheckInDate" < "CheckOutDate"),
    CONSTRAINT offer_option_total_check CHECK ("QuotedTotal" >= 0 AND "QuotedDeposit" >= 0)
);

ALTER TABLE efikas.reservation_offer
    ADD CONSTRAINT fk_reservation_offer_accepted_option FOREIGN KEY ("AcceptedOptionId")
        REFERENCES efikas.reservation_offer_option ("ReservationOfferOptionId") ON DELETE RESTRICT;

-- Every attempt to e-mail a guest is kept, including failures, so reception
-- can see whether an offer or confirmation actually left the hotel.
CREATE TABLE efikas.guest_email (
    "GuestEmailId" bigserial PRIMARY KEY,
    "Kind" varchar(32) NOT NULL,
    "ReservationOfferId" integer,
    "ReservationId" integer,
    "Recipient" varchar(160) NOT NULL,
    "Subject" varchar(200) NOT NULL,
    "Body" text NOT NULL,
    "Channel" varchar(16) NOT NULL,
    "Status" varchar(16) NOT NULL,
    "ErrorMessage" varchar(500),
    "SentBy" integer NOT NULL,
    "CreatedAt" timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT fk_guest_email_offer FOREIGN KEY ("ReservationOfferId")
        REFERENCES efikas.reservation_offer ("ReservationOfferId") ON DELETE RESTRICT,
    CONSTRAINT fk_guest_email_reservation FOREIGN KEY ("ReservationId")
        REFERENCES efikas.reservation ("ReservationId") ON DELETE RESTRICT,
    CONSTRAINT fk_guest_email_sent_by FOREIGN KEY ("SentBy")
        REFERENCES efikas.app_user ("UserId") ON DELETE RESTRICT,
    CONSTRAINT guest_email_kind_check CHECK ("Kind" IN ('OFFER', 'RESERVATION_CONFIRMATION')),
    CONSTRAINT guest_email_channel_check CHECK ("Channel" IN ('SMTP', 'SES', 'LOG')),
    CONSTRAINT guest_email_status_check CHECK ("Status" IN ('SENT', 'FAILED', 'LOGGED')),
    CONSTRAINT guest_email_target_check CHECK ("ReservationOfferId" IS NOT NULL OR "ReservationId" IS NOT NULL)
);

CREATE INDEX idx_guest_email_offer ON efikas.guest_email ("ReservationOfferId") WHERE "ReservationOfferId" IS NOT NULL;
CREATE INDEX idx_guest_email_reservation ON efikas.guest_email ("ReservationId") WHERE "ReservationId" IS NOT NULL;
