package org.unibl.etf.blueStars.services;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.*;
import org.unibl.etf.blueStars.models.enums.AuditEvent;
import org.unibl.etf.blueStars.models.enums.BookingSource;
import org.unibl.etf.blueStars.models.enums.GuestEmailKind;
import org.unibl.etf.blueStars.models.enums.GuestEmailStatus;
import org.unibl.etf.blueStars.models.enums.ReservationOfferStatus;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.models.responses.*;
import org.unibl.etf.blueStars.repositories.*;
import org.unibl.etf.blueStars.services.guestmail.GuestEmailService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Saved offers with several priced options. An offer does not hold a room:
 * accepting an option replays its booking request with the quoted total, so
 * the reservation is created only if the price and the room are still the same.
 */
@Service
@RequiredArgsConstructor
public class ReservationOfferService {
    private static final java.time.ZoneId HOTEL_ZONE = java.time.ZoneId.of("Europe/Sarajevo");

    private final ReservationOfferRepository offerRepository;
    private final ApartmentRepository apartmentRepository;
    private final ReservationRepository reservationRepository;
    private final AppUserRepository appUserRepository;
    private final ReservationService reservationService;
    private final GuestEmailService guestEmailService;
    private final AuditLogService auditLogService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public PageResponse<ReservationOfferResponse> list(String query, ReservationOfferStatus status, Pageable pageable) {
        Specification<ReservationOffer> specification = Specification.unrestricted();
        if (status != null) {
            specification = specification.and((root, q, builder) -> builder.equal(root.get("status"), status));
        }
        if (query != null && !query.isBlank()) {
            String search = "%" + query.strip().toLowerCase(Locale.ROOT)
                    .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            specification = specification.and((root, q, builder) -> builder.or(
                    builder.like(builder.lower(root.get("offerCode")), search, '!'),
                    builder.like(builder.lower(root.get("guestName")), search, '!'),
                    builder.like(builder.lower(builder.coalesce(root.get("guestEmail"), "")), search, '!')));
        }
        return PageResponse.from(offerRepository.findAll(specification, pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public ReservationOfferResponse find(Integer offerId) {
        return toResponse(requireOffer(offerId));
    }

    @Transactional
    public ReservationOfferResponse create(CreateReservationOfferRequest request, String actorEmail) {
        AppUser actor = requireActor(actorEmail);
        ReservationOffer offer = new ReservationOffer();
        offer.setOfferCode("P" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase(Locale.ROOT));
        offer.setGuestName(request.guestName().trim());
        offer.setGuestEmail(normalize(request.guestEmail()));
        offer.setGuestPhone(normalize(request.guestPhone()));
        offer.setBookingSource(request.bookingSource() == null ? BookingSource.RECEPTION : request.bookingSource());
        offer.setValidUntil(request.validUntil());
        offer.setNote(normalize(request.note()));
        offer.setStatus(ReservationOfferStatus.DRAFT);
        offer.setCreatedBy(actor);
        for (OfferOptionRequest option : request.options()) {
            addOptionEntity(offer, option);
        }
        offerRepository.saveAndFlush(offer);
        auditLogService.record(AuditEvent.RESERVATION_OFFER_CREATED, actor, null, null, null,
                "Offer " + offer.getOfferCode() + " saved with " + offer.getOptions().size() + " option(s).");
        return toResponse(offer);
    }

    @Transactional
    public ReservationOfferResponse addOption(Integer offerId, OfferOptionRequest request, String actorEmail) {
        ReservationOffer offer = lockOpenOffer(offerId);
        if (offer.getOptions().size() >= 10) {
            throw new DomainConflictException("An offer can have at most 10 options.");
        }
        addOptionEntity(offer, request);
        offerRepository.saveAndFlush(offer);
        auditLogService.record(AuditEvent.RESERVATION_OFFER_UPDATED, requireActor(actorEmail), null, null, null,
                "Option added to offer " + offer.getOfferCode() + ".");
        return toResponse(offer);
    }

    @Transactional
    public ReservationOfferResponse removeOption(Integer offerId, Integer optionId, String actorEmail) {
        ReservationOffer offer = lockOpenOffer(offerId);
        ReservationOfferOption option = requireOption(offer, optionId);
        if (offer.getOptions().size() == 1) {
            throw new DomainConflictException("An offer needs at least one option. Decline the offer instead.");
        }
        offer.getOptions().remove(option);
        offerRepository.saveAndFlush(offer);
        auditLogService.record(AuditEvent.RESERVATION_OFFER_UPDATED, requireActor(actorEmail), null, null, null,
                "Option " + option.getOptionNumber() + " removed from offer " + offer.getOfferCode() + ".");
        return toResponse(offer);
    }

    @Transactional
    public ReservationOfferResponse updateValidity(Integer offerId, UpdateOfferValidityRequest request, String actorEmail) {
        ReservationOffer offer = offerRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new EntityNotFoundException("Offer not found."));
        if (offer.getStatus() != ReservationOfferStatus.DRAFT && offer.getStatus() != ReservationOfferStatus.SENT
                && offer.getStatus() != ReservationOfferStatus.EXPIRED) {
            throw new DomainConflictException("Only an open or expired offer can get a new validity date.");
        }
        java.time.LocalDate latestArrival = offer.getOptions().stream().map(ReservationOfferOption::getCheckInDate)
                .max(java.time.LocalDate::compareTo).orElseThrow();
        if (latestArrival.isBefore(today())) {
            throw new DomainConflictException(
                    "The arrival dates of all options have passed. Create a new offer with new dates.");
        }
        if (request.validUntil().isAfter(endOfArrivalDay(latestArrival))) {
            throw new IllegalArgumentException("The offer must expire no later than the arrival day.");
        }
        offer.setValidUntil(request.validUntil());
        if (offer.getStatus() == ReservationOfferStatus.EXPIRED) {
            offer.setStatus(ReservationOfferStatus.DRAFT);
            offer.setCloseReason(null);
        }
        offerRepository.saveAndFlush(offer);
        auditLogService.record(AuditEvent.RESERVATION_OFFER_UPDATED, requireActor(actorEmail), null, null, null,
                "Offer " + offer.getOfferCode() + " valid until " + request.validUntil() + ".");
        return toResponse(offer);
    }

    @Transactional
    public ReservationOfferResponse send(Integer offerId, String actorEmail) {
        ReservationOffer offer = lockOpenOffer(offerId);
        if (offer.getGuestEmail() == null) {
            throw new DomainConflictException("Add the guest's e-mail address before sending the offer.");
        }
        List<GuestEmailService.OptionText> options = offer.getOptions().stream()
                .filter(option -> !option.getCheckInDate().isBefore(today()))
                .map(option -> new GuestEmailService.OptionText(option.getOptionNumber(), option.getLabel(),
                        option.getApartment().getType().getName(), option.getCheckInDate(), option.getCheckOutDate(),
                        option.getAdultCount(), option.getChildCount(), readPricing(option)))
                .toList();
        if (options.isEmpty()) {
            throw new DomainConflictException("The arrival dates of all options have passed. Add a new option first.");
        }
        AppUser actor = requireActor(actorEmail);
        GuestEmail email = guestEmailService.deliver(GuestEmailKind.OFFER, offer, null, offer.getGuestEmail(),
                guestEmailService.offerMessage(offer, options), actor);
        if (email.getStatus() != GuestEmailStatus.FAILED) {
            offer.setStatus(ReservationOfferStatus.SENT);
        }
        offerRepository.saveAndFlush(offer);
        auditLogService.record(AuditEvent.RESERVATION_OFFER_SENT, actor, null, null, null,
                "Offer " + offer.getOfferCode() + " e-mail " + email.getStatus().name().toLowerCase(Locale.ROOT) + ".");
        return toResponse(offer);
    }

    @Transactional(readOnly = true)
    public List<GuestEmailResponse> emails(Integer offerId) {
        requireOffer(offerId);
        return guestEmailService.forOffer(offerId);
    }

    @Transactional
    public ReservationOfferResponse accept(Integer offerId, AcceptOfferRequest request, String actorEmail) {
        ReservationOffer offer = lockOpenOffer(offerId);
        ReservationOfferOption option = requireOption(offer, request.optionId());
        if (option.getCheckInDate().isBefore(today())) {
            // A stay cannot start in the past, even if the offer itself is still valid.
            throw new DomainConflictException("The arrival date of option " + option.getOptionNumber()
                    + " has passed. Add a new option with new dates.");
        }
        CreateReservationRequest stored = readBooking(option);
        BookingContactRequest contact = stored.contact() != null ? stored.contact()
                : new BookingContactRequest(offer.getBookingSource(), offer.getGuestName(), offer.getGuestPhone(),
                offer.getGuestEmail(), null, null, null, null, null, null);
        CreateReservationRequest booking = new CreateReservationRequest(stored.apartmentId(), stored.checkInDate(),
                stored.checkOutDate(), stored.adultCount(), stored.childCount(), stored.nightlyRate(),
                stored.ratePlanId(), stored.stayPackageId(), stored.promotionCode(), stored.voucherCode(),
                stored.extraServices(), stored.depositRequired(), stored.note(), option.getQuotedTotal(), contact,
                request.depositDueAt(), stored.waitlistId());
        ReservationDetailsResponse reservation = reservationService.create(booking, actorEmail);
        offer.setStatus(ReservationOfferStatus.ACCEPTED);
        offer.setAcceptedOption(option);
        offer.setReservation(reservationRepository.getReferenceById(reservation.reservationId()));
        offer.setCloseReason(null);
        offerRepository.saveAndFlush(offer);
        auditLogService.record(AuditEvent.RESERVATION_OFFER_ACCEPTED, requireActor(actorEmail),
                reservationRepository.getReferenceById(reservation.reservationId()), null, null,
                "Offer " + offer.getOfferCode() + " option " + option.getOptionNumber() + " accepted.");
        return toResponse(offer);
    }

    @Transactional
    public ReservationOfferResponse decline(Integer offerId, CloseOfferRequest request, String actorEmail) {
        ReservationOffer offer = offerRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new EntityNotFoundException("Offer not found."));
        if (offer.getStatus() != ReservationOfferStatus.DRAFT && offer.getStatus() != ReservationOfferStatus.SENT
                && offer.getStatus() != ReservationOfferStatus.EXPIRED) {
            throw new DomainConflictException("Only an open offer can be declined.");
        }
        offer.setStatus(ReservationOfferStatus.DECLINED);
        offer.setCloseReason(request.reason().trim());
        offerRepository.saveAndFlush(offer);
        auditLogService.record(AuditEvent.RESERVATION_OFFER_UPDATED, requireActor(actorEmail), null, null, null,
                "Offer " + offer.getOfferCode() + " declined. " + request.reason().trim());
        return toResponse(offer);
    }

    /** Marks offers whose validity date passed; they can be reopened with a new date. */
    @Scheduled(fixedDelayString = "${bluestars.reservations.offer-sweep-ms:60000}")
    @Transactional
    public int expireLapsedOffers() {
        List<ReservationOffer> lapsed = offerRepository.findLapsed(Instant.now(), today(), PageRequest.of(0, 100));
        lapsed.forEach(offer -> {
            offer.setStatus(ReservationOfferStatus.EXPIRED);
            boolean stayPassed = offer.getOptions().stream().allMatch(option -> option.getCheckInDate().isBefore(today()));
            offer.setCloseReason(stayPassed ? "The arrival dates of all options have passed." : "Offer validity date passed.");
        });
        offerRepository.flush();
        return lapsed.size();
    }

    private void addOptionEntity(ReservationOffer offer, OfferOptionRequest request) {
        CreateReservationRequest booking = request.booking();
        CreateReservationRequest normalized = new CreateReservationRequest(booking.apartmentId(), booking.checkInDate(),
                booking.checkOutDate(), booking.adultCount(), booking.childCount(), booking.nightlyRate(),
                booking.ratePlanId(), booking.stayPackageId(), booking.promotionCode(), booking.voucherCode(),
                booking.extraServices() == null ? List.of() : booking.extraServices(), booking.depositRequired(),
                booking.note(), null, booking.contact(), null, booking.waitlistId());
        if (booking.checkInDate().isBefore(today())) {
            throw new IllegalArgumentException("The arrival date cannot be in the past.");
        }
        if (offer.getValidUntil() != null && offer.getValidUntil().isAfter(endOfArrivalDay(booking.checkInDate()))) {
            throw new IllegalArgumentException("The offer must expire no later than the arrival day.");
        }
        ReservationPricingResponse pricing = reservationService.quote(normalized);
        Apartment apartment = apartmentRepository.findById(booking.apartmentId())
                .orElseThrow(() -> new EntityNotFoundException("Apartment not found."));
        ReservationOfferOption option = new ReservationOfferOption();
        option.setOffer(offer);
        option.setOptionNumber(offer.getOptions().stream().mapToInt(ReservationOfferOption::getOptionNumber)
                .max().orElse(0) + 1);
        option.setLabel(normalize(request.label()));
        option.setApartment(apartment);
        option.setCheckInDate(booking.checkInDate());
        option.setCheckOutDate(booking.checkOutDate());
        option.setAdultCount(booking.adultCount());
        option.setChildCount(booking.childCount());
        option.setBookingRequest(write(normalized));
        option.setPricingSnapshot(write(pricing));
        option.setQuotedTotal(pricing.totalDue());
        option.setQuotedDeposit(pricing.depositRequired());
        offer.getOptions().add(option);
    }

    private ReservationOffer lockOpenOffer(Integer offerId) {
        ReservationOffer offer = offerRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new EntityNotFoundException("Offer not found."));
        if (offer.getStatus() != ReservationOfferStatus.DRAFT && offer.getStatus() != ReservationOfferStatus.SENT) {
            throw new DomainConflictException("The offer is closed. Set a new validity date or create a new offer.");
        }
        if (!offer.getValidUntil().isAfter(Instant.now())) {
            throw new DomainConflictException("The offer has expired. Set a new validity date before continuing.");
        }
        return offer;
    }

    private static java.time.LocalDate today() {
        return java.time.LocalDate.now(HOTEL_ZONE);
    }

    private static Instant endOfArrivalDay(java.time.LocalDate arrival) {
        return arrival.plusDays(1).atStartOfDay(HOTEL_ZONE).toInstant();
    }

    private static ReservationOfferOption requireOption(ReservationOffer offer, Integer optionId) {
        return offer.getOptions().stream()
                .filter(option -> option.getReservationOfferOptionId().equals(optionId)).findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Option is not part of this offer."));
    }

    private ReservationOffer requireOffer(Integer offerId) {
        return offerRepository.findById(offerId).orElseThrow(() -> new EntityNotFoundException("Offer not found."));
    }

    private AppUser requireActor(String email) {
        return appUserRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found."));
    }

    private ReservationOfferResponse toResponse(ReservationOffer offer) {
        boolean open = offer.getStatus() == ReservationOfferStatus.DRAFT || offer.getStatus() == ReservationOfferStatus.SENT;
        List<ReservationOfferOptionResponse> options = offer.getOptions().stream().map(option ->
                new ReservationOfferOptionResponse(option.getReservationOfferOptionId(), option.getOptionNumber(),
                        option.getLabel(), option.getApartment().getApartmentId(), option.getApartment().getName(),
                        option.getApartment().getType().getName(), option.getCheckInDate(), option.getCheckOutDate(),
                        ChronoUnit.DAYS.between(option.getCheckInDate(), option.getCheckOutDate()),
                        option.getAdultCount(), option.getChildCount(), option.getQuotedTotal(),
                        option.getQuotedDeposit(), readPricing(option), readBooking(option), option.getCreatedAt(),
                        option.getCheckInDate().isBefore(today())))
                .toList();
        GuestEmailResponse lastEmail = offer.getReservationOfferId() == null ? null
                : guestEmailService.forOffer(offer.getReservationOfferId()).stream().findFirst().orElse(null);
        Reservation reservation = offer.getReservation();
        return new ReservationOfferResponse(offer.getReservationOfferId(), offer.getOfferCode(), offer.getStatus(),
                open && (!offer.getValidUntil().isAfter(Instant.now())
                        || offer.getOptions().stream().allMatch(option -> option.getCheckInDate().isBefore(today()))),
                offer.getGuestName(), offer.getGuestEmail(),
                offer.getGuestPhone(), offer.getBookingSource(), offer.getValidUntil(), offer.getNote(),
                offer.getCloseReason(),
                offer.getAcceptedOption() == null ? null : offer.getAcceptedOption().getReservationOfferOptionId(),
                reservation == null ? null : reservation.getReservationId(),
                reservation == null ? null : reservation.getConfirmationCode(), options, lastEmail,
                offer.getVersion(), offer.getCreatedAt(), offer.getUpdatedAt());
    }

    private CreateReservationRequest readBooking(ReservationOfferOption option) {
        return read(option.getBookingRequest(), CreateReservationRequest.class);
    }

    private ReservationPricingResponse readPricing(ReservationOfferOption option) {
        return read(option.getPricingSnapshot(), ReservationPricingResponse.class);
    }

    private <T> T read(String json, Class<T> type) {
        try {
            // Stored snapshots must stay readable when request records gain or lose fields.
            return objectMapper.readerFor(type)
                    .without(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                    .readValue(json);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Stored offer data could not be read.", ex);
        }
    }

    private String write(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Offer data could not be stored.", ex);
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
