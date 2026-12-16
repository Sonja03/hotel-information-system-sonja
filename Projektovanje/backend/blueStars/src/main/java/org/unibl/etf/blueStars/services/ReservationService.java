package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.*;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.enums.CheckInClaimAction;
import org.unibl.etf.blueStars.models.enums.AuditEvent;
import org.unibl.etf.blueStars.models.enums.ApartmentOperationalStatus;
import org.unibl.etf.blueStars.models.enums.TaskPriority;
import org.unibl.etf.blueStars.models.requests.ChangeReservationStatusRequest;
import org.unibl.etf.blueStars.models.requests.CreateReservationRequest;
import org.unibl.etf.blueStars.models.requests.ExtraServiceSelectionRequest;
import org.unibl.etf.blueStars.models.requests.UpdateReservationStayRequest;
import org.unibl.etf.blueStars.models.requests.CreateTaskRequest;
import org.unibl.etf.blueStars.models.responses.*;
import org.unibl.etf.blueStars.models.responses.errors.ApiErrorCode;
import org.unibl.etf.blueStars.repositories.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.time.Duration;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReservationService {
    private final ReservationWaitlistService reservationWaitlistService;
    private static final ZoneId HOTEL_ZONE = ZoneId.of("Europe/Sarajevo");
    private final ReservationRepository reservationRepository;
    private final ReservationStatusHistoryRepository statusHistoryRepository;
    private final ReservationCheckInClaimHistoryRepository claimHistoryRepository;
    private final ApartmentRepository apartmentRepository;
    private final ApartmentUnavailabilityRepository unavailabilityRepository;
    private final AppUserRepository appUserRepository;
    private final PaymentRepository paymentRepository;
    private final AuditLogService auditLogService;
    private final RatePlanRepository ratePlanRepository;
    private final StayPackageRepository stayPackageRepository;
    private final ExtraServiceRepository extraServiceRepository;
    private final ReservationExtraServiceRepository reservationExtraServiceRepository;
    private final PromotionRepository promotionRepository;
    private final VoucherRepository voucherRepository;
    private final ReservationPricingService reservationPricingService;
    private final SpecializationRepository specializationRepository;
    private final ApartmentStatusHistoryRepository apartmentHistory;
    private final TaskService taskService;
    private final ReservationGroupRoomRepository reservationGroupRoomRepository;
    private final CancellationPenaltyService cancellationPenaltyService;

    @Transactional(readOnly = true)
    public PageResponse<AvailableApartmentResponse> findAvailability(
            LocalDate checkInDate,
            LocalDate checkOutDate,
            Integer guestCount,
            Integer apartmentTypeId,
            Pageable pageable
    ) {
        validatePeriod(checkInDate, checkOutDate);
        Page<AvailableApartmentResponse> page = apartmentRepository
                .findAvailable(checkInDate, checkOutDate, guestCount, apartmentTypeId, pageable)
                .map(ReservationService::toAvailableApartment);
        return PageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReservationDetailsResponse> findAll(
            Integer apartmentId,
            ReservationStatus status,
            LocalDate from,
            LocalDate to,
            Pageable pageable
    ) {
        return findAll(apartmentId, status, from, to, null, pageable);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReservationDetailsResponse> findAll(
            Integer apartmentId, ReservationStatus status, LocalDate from, LocalDate to,
            String searchText, Pageable pageable
    ) {
        if ((from == null) != (to == null)) {
            throw new IllegalArgumentException("Both from and to are required when filtering by stay period.");
        }
        if (from != null) {
            validatePeriod(from, to);
        }
        Specification<Reservation> specification = Specification.unrestricted();
        if (apartmentId != null) {
            specification = specification.and((root, query, builder) ->
                    builder.equal(root.get("apartment").get("apartmentId"), apartmentId));
        }
        if (status != null) {
            specification = specification.and((root, query, builder) -> builder.equal(root.get("status"), status));
        }
        if (from != null) {
            specification = specification.and((root, query, builder) -> builder.and(
                    builder.lessThan(root.get("checkInDate"), to),
                    builder.greaterThan(root.get("checkOutDate"), from)));
        }
        if (searchText != null && !searchText.isBlank()) {
            String search = "%" + searchText.strip().toLowerCase(Locale.ROOT)
                    .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            specification = specification.and((root, query, builder) -> builder.or(
                    builder.like(builder.lower(root.get("confirmationCode")), search, '!'),
                    builder.like(builder.lower(root.get("contact").get("holderName")), search, '!'),
                    builder.like(builder.lower(root.get("contact").get("externalReference")), search, '!')));
        }
        return PageResponse.from(reservationRepository.findAll(specification, pageable).map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public ReservationDetailsResponse findById(Integer reservationId) {
        return toResponse(requireReservation(reservationId));
    }

    @Transactional(readOnly = true)
    public Reservation requireEntity(Integer reservationId) {
        return requireReservation(reservationId);
    }

    @Transactional
    public ReservationDetailsResponse create(CreateReservationRequest request, String actorEmail) {
        return toResponse(createEntity(request, actorEmail, null));
    }

    /**
     * Creates one reservation. A group reservation may use rooms held by its own block.
     * Runs inside the caller's transaction, so a group confirmation is all-or-nothing.
     */
    @Transactional
    Reservation createEntity(CreateReservationRequest request, String actorEmail, ReservationGroup group) {
        reservationWaitlistService.validateBooking(request, true);
        Apartment apartment = apartmentRepository.findByIdForUpdate(request.apartmentId())
                .orElseThrow(() -> new EntityNotFoundException("Apartment not found."));
        PreparedBooking booking = prepare(request, apartment, true,
                group == null ? null : group.getReservationGroupId());
        Reservation reservation = booking.reservation();
        reservation.setGroup(group);
        BigDecimal totalDue = booking.price().totalDue();
        if (request.expectedTotal() != null && request.expectedTotal().compareTo(totalDue) != 0) {
            throw new DomainConflictException(ApiErrorCode.RESERVATION_PRICE_CHANGED,
                    "The price changed. Request a new quote before confirming.");
        }
        reservation.setConfirmationCode("R" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase());
        AppUser actor = requireActor(actorEmail);
        reservation.setCreatedBy(actor);
        Reservation saved = reservationRepository.save(reservation);
        reservationExtraServiceRepository.saveAll(booking.extras());
        if (booking.voucher() != null) {
            booking.voucher().setRedeemedReservation(saved);
        }
        appendStatus(saved, saved.getStatus(), actor,
                saved.getStatus() == ReservationStatus.PENDING_DEPOSIT
                        ? "Reservation created; awaiting deposit." : "Reservation confirmed.");
        auditLogService.record(AuditEvent.RESERVATION_CREATED, actor, saved, apartment, null,
                "Reservation created.");
        reservationRepository.flush();
        reservationWaitlistService.linkBooking(request.waitlistId(), saved.getReservationId());
        return saved;
    }

    @Transactional(readOnly = true)
    public ReservationPricingResponse quote(CreateReservationRequest request) {
        return quote(request, null);
    }

    /**
     * Price preview; rooms held by {@code groupId} count as available for that group.
     * A refused quote never rolls back the caller, so a group can price room after room.
     */
    @Transactional(readOnly = true, noRollbackFor = {
            DomainConflictException.class, IllegalArgumentException.class, EntityNotFoundException.class})
    public ReservationPricingResponse quote(CreateReservationRequest request, Integer groupId) {
        reservationWaitlistService.validateBooking(request, false);
        Apartment apartment = apartmentRepository.findById(request.apartmentId())
                .orElseThrow(() -> new EntityNotFoundException("Apartment not found."));
        return prepare(request, apartment, false, groupId).price();
    }

    /** True when the room can be booked for the stay; rooms held by {@code groupId} count as available. */
    @Transactional(readOnly = true)
    public boolean isBookable(Integer apartmentId, LocalDate checkInDate, LocalDate checkOutDate, Integer groupId) {
        try {
            ensureAvailable(apartmentId, checkInDate, checkOutDate, null, groupId);
            return true;
        } catch (DomainConflictException ex) {
            return false;
        }
    }

    private PreparedBooking prepare(CreateReservationRequest request, Apartment apartment, boolean lockVoucher,
                                    Integer groupId) {
        validatePeriod(request.checkInDate(), request.checkOutDate());
        long guestCount = (long) request.adultCount() + request.childCount();
        validateApartment(apartment, guestCount);
        ensureAvailable(apartment.getApartmentId(), request.checkInDate(), request.checkOutDate(), null, groupId);
        RatePlan ratePlan = requireActiveRatePlan(request.ratePlanId());
        StayPackage stayPackage = request.stayPackageId() == null ? null : requireActivePackage(request.stayPackageId());

        Reservation reservation = new Reservation();
        reservation.setApartment(apartment);
        reservation.setApartmentTypeSnapshot(apartment.getType());
        reservation.setCheckInDate(request.checkInDate());
        reservation.setCheckOutDate(request.checkOutDate());
        reservation.setGuestQuantity((int) guestCount);
        reservation.setAdultCount(request.adultCount());
        reservation.setChildCount(request.childCount());
        reservation.setNightlyRate(request.nightlyRate() == null
                ? apartment.getType().getDefaultNightlyRate()
                : request.nightlyRate());
        reservation.setRatePlanName(ratePlan.getName());
        cancellationPenaltyService.snapshotTerms(reservation, ratePlan);
        reservation.setBoardType(ratePlan.getBoardType());
        reservation.setBoardSupplementPerNight(ratePlan.getBoardSupplementPerNight());
        reservation.setPackageName(stayPackage == null ? null : stayPackage.getName());
        reservation.setPackagePrice(stayPackage == null ? BigDecimal.ZERO : stayPackage.getPrice());
        reservation.setPromotionDiscount(BigDecimal.ZERO);
        reservation.setVoucherAmount(BigDecimal.ZERO);
        reservation.setDepositRequired(request.depositRequired() == null ? BigDecimal.ZERO : request.depositRequired());
        reservation.setDepositDueAt(depositDeadline(request, reservation.getDepositRequired()));
        if (request.contact() != null) {
            reservation.setContact(new BookingContact(request.contact()));
            if (request.nightlyRate() != null && reservation.getContact().getRateOverrideReason() == null) {
                throw new IllegalArgumentException("Enter the reason for the custom nightly rate.");
            }
        }
        reservation.setNote(normalizeNullable(request.note()));
        reservation.setStatus(reservation.getDepositRequired().signum() > 0
                ? ReservationStatus.PENDING_DEPOSIT : ReservationStatus.CONFIRMED);
        List<ReservationExtraService> extras = buildExtraServices(reservation, request.extraServices());
        BigDecimal subtotal = reservationPricingService.calculate(reservation, extras).totalDue();
        Voucher voucher = applyPromotionAndVoucher(reservation, subtotal, request.promotionCode(),
                request.voucherCode(), lockVoucher);
        ReservationPricingResponse price = reservationPricingService.calculate(reservation, extras);
        if (reservation.getDepositRequired().compareTo(price.totalDue()) > 0) {
            throw new DomainConflictException(ApiErrorCode.RESERVATION_DEPOSIT_EXCEEDS_TOTAL,
                    "The required deposit cannot exceed the reservation total.");
        }
        return new PreparedBooking(reservation, extras, voucher, price);
    }

    private record PreparedBooking(Reservation reservation, List<ReservationExtraService> extras,
                                   Voucher voucher, ReservationPricingResponse price) {}

    private static Instant depositDeadline(CreateReservationRequest request, BigDecimal deposit) {
        Instant requested = request.depositDueAt();
        if (deposit.signum() == 0) {
            if (requested != null) {
                throw new IllegalArgumentException("Set a deposit amount before specifying its deadline.");
            }
            return null;
        }
        Instant now = Instant.now();
        Instant latest = request.checkInDate().plusDays(1).atStartOfDay(HOTEL_ZONE).toInstant();
        Instant defaultDeadline = now.plus(Duration.ofHours(24));
        Instant due = requested != null ? requested : (defaultDeadline.isBefore(latest) ? defaultDeadline : latest);
        if (!due.isAfter(now) || due.isAfter(latest)) {
            throw new IllegalArgumentException("Deposit is due after the present time and by the end of the arrival date.");
        }
        return due;
    }

    @Scheduled(fixedDelayString = "${bluestars.reservations.deposit-sweep-ms:15000}")
    @Transactional
    public void expireDueDeposits() {
        for (Reservation reservation : reservationRepository.findDueDeposits(Instant.now(), PageRequest.of(0, 50))) {
            if (reservation.getStatus() != ReservationStatus.PENDING_DEPOSIT) {
                continue;
            }
            cancellationPenaltyService.applyOnClose(reservation, ReservationStatus.EXPIRED);
            reservation.setStatus(ReservationStatus.EXPIRED);
            appendStatus(reservation, ReservationStatus.EXPIRED, null, "Deposit deadline expired.");
            reservationRepository.flush();
            releaseVoucher(reservation.getReservationId());
        }
    }

    @Transactional
    public ReservationDetailsResponse updateStay(
            Integer reservationId, UpdateReservationStayRequest request, String actorEmail
    ) {
        Reservation reservation = lockReservation(reservationId);
        boolean inHouse = reservation.getStatus() == ReservationStatus.CHECKED_IN;
        if (reservation.getStatus() != ReservationStatus.CONFIRMED
                && reservation.getStatus() != ReservationStatus.PENDING_DEPOSIT && !inHouse) {
            throw new DomainConflictException("Only an active reservation can be changed.");
        }
        if (request.expectedVersion() != null && !Objects.equals(reservation.getVersion(), request.expectedVersion())) {
            throw new DomainConflictException("The reservation was changed by another agent. Reload before editing.");
        }
        LocalDate previousArrival = reservation.getCheckInDate();
        LocalDate previousDeparture = reservation.getCheckOutDate();
        LocalDate arrival = request.checkInDate() == null ? previousArrival : request.checkInDate();
        LocalDate departure = request.checkOutDate();
        LocalDate hotelToday = LocalDate.now(HOTEL_ZONE);
        if (inHouse && !arrival.equals(previousArrival)) {
            throw new DomainConflictException("Arrival date cannot change after check-in.");
        }
        if (!arrival.equals(previousArrival) && arrival.isBefore(hotelToday)) {
            throw new IllegalArgumentException("The new arrival date cannot be in the past.");
        }
        validatePeriod(arrival, departure);
        if (inHouse && !departure.isAfter(hotelToday)) {
            throw new DomainConflictException("Use early check-out for a departure today.");
        }
        Integer previousRoomId = reservation.getApartment().getApartmentId();
        Integer roomId = request.apartmentId() == null ? previousRoomId : request.apartmentId();
        boolean moving = !roomId.equals(previousRoomId);
        String reason = normalizeNullable(request.reason());
        if (moving && reason == null) {
            throw new IllegalArgumentException("A room change requires a reason.");
        }
        if (!moving && arrival.equals(previousArrival) && departure.equals(previousDeparture)) {
            return toResponse(reservation);
        }
        if (reservation.getStatus() == ReservationStatus.PENDING_DEPOSIT
                && reservation.getDepositDueAt().isAfter(arrival.plusDays(1).atStartOfDay(HOTEL_ZONE).toInstant())) {
            throw new DomainConflictException("The new arrival date is before the agreed deposit deadline.");
        }

        Apartment first = lockApartment(Math.min(previousRoomId, roomId));
        Apartment second = moving ? lockApartment(Math.max(previousRoomId, roomId)) : first;
        Apartment oldRoom = first.getApartmentId().equals(previousRoomId) ? first : second;
        Apartment target = first.getApartmentId().equals(roomId) ? first : second;
        validateApartment(target, reservation.getGuestQuantity());
        LocalDate roomFrom = inHouse && moving ? hotelToday : reservation.getRoomAssignedFrom();
        LocalDate availabilityFrom = roomFrom == null ? arrival : roomFrom;
        if (moving && inHouse && (target.getOperationalStatus() != ApartmentOperationalStatus.READY
                || reservationRepository.existsByApartmentApartmentIdAndStatusIn(roomId, Set.of(ReservationStatus.CHECKED_IN)))) {
            throw new DomainConflictException(ApiErrorCode.RESERVATION_UNAVAILABLE, "The replacement room must be vacant and ready.");
        }
        ensureAvailable(roomId, availabilityFrom, departure, reservationId,
                reservation.getGroup() == null ? null : reservation.getGroup().getReservationGroupId());
        BigDecimal updatedTotal = reservationPricingService.totalDueForStay(
                reservation, arrival, departure);
        if (reservation.getStatus() == ReservationStatus.PENDING_DEPOSIT
                && updatedTotal.compareTo(reservation.getDepositRequired()) < 0) {
            throw new DomainConflictException("The amended total cannot be below the agreed deposit.");
        }
        if (paymentRepository.netPaid(reservationId).compareTo(updatedTotal) > 0) {
            throw new DomainConflictException(
                    "Adjust or reverse payments before shortening the stay below the paid amount.");
        }
        AppUser actor = requireActor(actorEmail);
        if (moving && inHouse) {
            queueCleaningAfterMove(reservation, oldRoom, actor);
        } else if (moving || !arrival.equals(previousArrival)) {
            clearCheckInClaim(reservation, actor);
        }
        reservation.setApartment(target);
        reservation.setRoomAssignedFrom(roomFrom);
        reservation.setCheckInDate(arrival);
        reservation.setCheckOutDate(departure);
        reservationRepository.saveAndFlush(reservation);
        String change = "Room " + oldRoom.getName() + " (" + previousArrival + " to " + previousDeparture
                + ") → " + target.getName() + " (" + arrival + " to " + departure + ").";
        String historyReason = reason == null ? change : change + " " + reason;
        appendStatus(reservation, reservation.getStatus(), actor,
                historyReason.substring(0, Math.min(historyReason.length(), 300)));
        auditLogService.record(AuditEvent.RESERVATION_STAY_UPDATED, actor, reservation,
                oldRoom, null, historyReason.substring(0, Math.min(historyReason.length(), 500)));
        return toResponse(reservation);
    }

    private Apartment lockApartment(Integer id) {
        return apartmentRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Apartment not found."));
    }

    private void queueCleaningAfterMove(Reservation reservation, Apartment apartment, AppUser actor) {
        apartment.setOperationalStatus(ApartmentOperationalStatus.DIRTY);
        ApartmentStatusHistory history = new ApartmentStatusHistory();
        history.setApartment(apartment);
        history.setStatus(ApartmentOperationalStatus.DIRTY);
        history.setChangedBy(actor);
        history.setReason("Reservation moved to another room.");
        apartmentHistory.save(history);
        Specialization cleaning = specializationRepository.findByCode("CLEANING")
                .orElseThrow(() -> new EntityNotFoundException("Cleaning specialization not found."));
        taskService.create(actor.getEmail(), new CreateTaskRequest(cleaning.getSpecializationId(),
                apartment.getApartmentId(), reservation.getReservationId(), "Clean room after guest move",
                "Prepare " + apartment.getName() + " after the guest moved to another room.", TaskPriority.HIGH));
    }

    @Transactional
    public ReservationDetailsResponse changeStatus(
            Integer reservationId, ChangeReservationStatusRequest request, String actorEmail
    ) {
        Reservation reservation = lockReservation(reservationId);
        if (reservation.getStatus() == request.status()) {
            return toResponse(reservation);
        }
        if ((reservation.getStatus() != ReservationStatus.CONFIRMED
                && reservation.getStatus() != ReservationStatus.PENDING_DEPOSIT)
                || (request.status() != ReservationStatus.CANCELLED && request.status() != ReservationStatus.NO_SHOW)) {
            throw new DomainConflictException("Only a confirmed or pending-deposit reservation can be cancelled or marked no-show.");
        }
        if (request.status() == ReservationStatus.NO_SHOW
                && (reservation.getStatus() != ReservationStatus.CONFIRMED
                || LocalDate.now().isBefore(reservation.getCheckInDate()))) {
            throw new DomainConflictException("A reservation cannot be marked no-show before its check-in date.");
        }
        AppUser actor = requireActor(actorEmail);
        cancellationPenaltyService.applyOnClose(reservation, request.status());
        if (request.expectedPenalty() != null
                && request.expectedPenalty().compareTo(reservation.getPenaltyAmount()) != 0) {
            throw new DomainConflictException("The cancellation penalty changed. Review the settlement again.");
        }
        clearCheckInClaim(reservation, actor);
        reservation.setStatus(request.status());
        String closingNote = request.reason().trim();
        if (reservation.getPenaltyAmount().signum() > 0) {
            closingNote += " Penalty " + reservation.getPenaltyAmount().toPlainString() + ".";
        }
        appendStatus(reservation, request.status(), actor, closingNote.substring(0, Math.min(closingNote.length(), 300)));
        auditLogService.record(request.status() == ReservationStatus.CANCELLED
                        ? AuditEvent.RESERVATION_CANCELLED : AuditEvent.RESERVATION_NO_SHOW,
                actor, reservation, reservation.getApartment(), null, request.reason().trim());
        reservationRepository.flush();
        if (request.status() == ReservationStatus.CANCELLED) {
            releaseVoucher(reservationId);
        }
        return toResponse(reservation);
    }

    private void releaseVoucher(Integer reservationId) {
        voucherRepository.findByRedeemedReservationReservationId(reservationId)
                .ifPresent(voucher -> voucher.setRedeemedReservation(null));
    }

    @Transactional(readOnly = true)
    public List<ReservationStatusHistoryResponse> statusHistory(Integer reservationId) {
        requireReservation(reservationId);
        return statusHistoryRepository
                .findByReservationReservationIdOrderByChangedAtDescReservationStatusHistoryIdDesc(reservationId)
                .stream().map(ReservationService::toHistoryResponse).toList();
    }

    private void ensureAvailable(
            Integer apartmentId, LocalDate checkInDate, LocalDate checkOutDate, Integer excludedReservationId,
            Integer ownGroupId
    ) {
        boolean reservationConflict = excludedReservationId == null
                ? reservationRepository.existsBlocking(apartmentId, checkInDate, checkOutDate)
                : reservationRepository.existsBlockingExcluding(
                        apartmentId, checkInDate, checkOutDate, excludedReservationId);
        if (reservationConflict || unavailabilityRepository.existsForStay(apartmentId, checkInDate, checkOutDate)
                || reservationGroupRoomRepository.existsOpenBlock(apartmentId, checkInDate, checkOutDate, ownGroupId)) {
            throw new DomainConflictException(ApiErrorCode.RESERVATION_UNAVAILABLE,
                    "The apartment is not available for the requested stay.");
        }
    }

    private static void validateApartment(Apartment apartment, long guestCount) {
        if (!apartment.isActive() || !apartment.getType().isActive()) {
            throw new DomainConflictException("The apartment or its type is inactive.");
        }
        if (guestCount > apartment.getType().getCapacity()) {
            throw new DomainConflictException("Guest count exceeds the apartment type capacity.");
        }
    }

    private RatePlan requireActiveRatePlan(Integer id) {
        RatePlan ratePlan = ratePlanRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Rate plan not found."));
        if (!ratePlan.isActive()) {
            throw new DomainConflictException("The selected rate plan is inactive.");
        }
        return ratePlan;
    }

    private StayPackage requireActivePackage(Integer id) {
        StayPackage stayPackage = stayPackageRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Stay package not found."));
        if (!stayPackage.isActive()) {
            throw new DomainConflictException("The selected stay package is inactive.");
        }
        return stayPackage;
    }

    private List<ReservationExtraService> buildExtraServices(Reservation reservation, List<ExtraServiceSelectionRequest> selections) {
        if (selections == null || selections.isEmpty()) {
            return List.of();
        }
        List<ReservationExtraService> services = new ArrayList<>();
        HashSet<Integer> selectedIds = new HashSet<>();
        for (var selection : selections) {
            if (!selectedIds.add(selection.extraServiceId())) {
                throw new DomainConflictException("The same extra service cannot be selected twice.");
            }
            ExtraService extra = extraServiceRepository.findById(selection.extraServiceId())
                    .orElseThrow(() -> new EntityNotFoundException("Extra service not found."));
            if (!extra.isActive()) {
                throw new DomainConflictException("The selected extra service is inactive.");
            }
            ReservationExtraService line = new ReservationExtraService();
            line.setReservation(reservation);
            line.setExtraService(extra);
            line.setServiceName(extra.getName());
            line.setPricingUnit(extra.getPricingUnit());
            line.setUnitPrice(extra.getPrice());
            line.setQuantity(selection.quantity());
            services.add(line);
        }
        return services;
    }

    private Voucher applyPromotionAndVoucher(Reservation reservation, BigDecimal subtotal, String promotionCode,
                                             String voucherCode, boolean lockVoucher) {
        if (promotionCode != null && !promotionCode.isBlank()) {
            Promotion promotion = promotionRepository.findByCodeIgnoreCase(promotionCode.trim())
                    .orElseThrow(() -> new DomainConflictException(ApiErrorCode.RESERVATION_PROMOTION_INVALID,
                            "Promotion code is not valid."));
            if (!promotion.isActive()) {
                throw new DomainConflictException(ApiErrorCode.RESERVATION_PROMOTION_INVALID, "Promotion code is inactive.");
            }
            BigDecimal discount = promotion.getDiscountType() == org.unibl.etf.blueStars.models.enums.DiscountType.PERCENT
                    ? subtotal.multiply(promotion.getValue()).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                    : promotion.getValue();
            reservation.setPromotionCode(promotion.getCode());
            reservation.setPromotionDiscount(discount.min(subtotal));
            subtotal = subtotal.subtract(reservation.getPromotionDiscount());
        }
        if (voucherCode != null && !voucherCode.isBlank()) {
            String code = voucherCode.trim();
            Voucher voucher = (lockVoucher ? voucherRepository.findByCodeForUpdate(code)
                    : voucherRepository.findByCodeIgnoreCase(code))
                    .orElseThrow(() -> new DomainConflictException(ApiErrorCode.RESERVATION_VOUCHER_INVALID,
                            "Voucher code is not valid."));
            if (!voucher.isActive() || voucher.getRedeemedReservation() != null) {
                throw new DomainConflictException(ApiErrorCode.RESERVATION_VOUCHER_INVALID,
                        "Voucher code has already been redeemed or is inactive.");
            }
            reservation.setVoucherCode(voucher.getCode());
            reservation.setVoucherAmount(voucher.getAmount().min(subtotal));
            return voucher;
        }
        return null;
    }

    private static void validatePeriod(LocalDate checkInDate, LocalDate checkOutDate) {
        if (checkInDate == null || checkOutDate == null || !checkInDate.isBefore(checkOutDate)) {
            throw new IllegalArgumentException("Check-in date must be before check-out date.");
        }
    }

    private Reservation requireReservation(Integer id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Reservation not found."));
    }

    private Reservation lockReservation(Integer id) {
        return reservationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new EntityNotFoundException("Reservation not found."));
    }

    private AppUser requireActor(String email) {
        return appUserRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found."));
    }

    private void appendStatus(Reservation reservation, ReservationStatus status, AppUser actor, String reason) {
        ReservationStatusHistory history = new ReservationStatusHistory();
        history.setReservation(reservation);
        history.setStatus(status);
        history.setChangedBy(actor);
        history.setReason(reason);
        statusHistoryRepository.save(history);
    }

    private void clearCheckInClaim(Reservation reservation, AppUser actor) {
        AppUser claimedBy = reservation.getCheckInClaimedBy();
        if (claimedBy == null) {
            return;
        }
        ReservationCheckInClaimHistory history = new ReservationCheckInClaimHistory();
        history.setReservation(reservation);
        history.setAction(CheckInClaimAction.RELEASED);
        history.setPreviousClaimedBy(claimedBy);
        history.setPerformedBy(actor);
        claimHistoryRepository.save(history);
        reservation.setCheckInClaimedBy(null);
        reservation.setCheckInClaimedAt(null);
    }

    private static AvailableApartmentResponse toAvailableApartment(Apartment apartment) {
        ApartmentType type = apartment.getType();
        return new AvailableApartmentResponse(
                apartment.getApartmentId(), apartment.getName(), apartment.getAddress(), apartment.getFloor(),
                type.getApartmentTypeId(), type.getName(), type.getCapacity(), type.getDefaultNightlyRate());
    }

    ReservationDetailsResponse toResponse(Reservation reservation) {
        return ReservationDetailsResponse.from(reservation, reservationPricingService.totalDue(reservation));
    }

    private static ReservationStatusHistoryResponse toHistoryResponse(ReservationStatusHistory history) {
        return new ReservationStatusHistoryResponse(
                history.getReservationStatusHistoryId(), history.getStatus(), history.getReason(),
                history.getChangedBy() == null ? null : history.getChangedBy().getUserId(), history.getChangedAt());
    }

    private static String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
