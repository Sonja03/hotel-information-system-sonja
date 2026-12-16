package org.unibl.etf.blueStars.services;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.unibl.etf.blueStars.exceptions.DomainConflictException;
import org.unibl.etf.blueStars.models.entities.*;
import org.unibl.etf.blueStars.models.enums.AuditEvent;
import org.unibl.etf.blueStars.models.enums.BookingSource;
import org.unibl.etf.blueStars.models.enums.ReservationGroupStatus;
import org.unibl.etf.blueStars.models.enums.ReservationStatus;
import org.unibl.etf.blueStars.models.requests.*;
import org.unibl.etf.blueStars.models.responses.ReservationGroupQuoteResponse;
import org.unibl.etf.blueStars.models.responses.ReservationGroupResponse;
import org.unibl.etf.blueStars.models.responses.ReservationGroupRoomResponse;
import org.unibl.etf.blueStars.models.responses.ReservationPricingResponse;
import org.unibl.etf.blueStars.models.responses.errors.ApiErrorCode;
import org.unibl.etf.blueStars.repositories.*;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Group dossier: holds several rooms for one party and confirms them together.
 * Confirmation is all-or-nothing; when a room is no longer available the whole
 * group goes back to review and no reservation is created.
 */
@Service
public class ReservationGroupService {
    private static final ZoneId HOTEL_ZONE = ZoneId.of("Europe/Sarajevo");
    private static final Duration DEFAULT_BLOCK = Duration.ofHours(48);
    private static final Set<ReservationStatus> CLOSED = EnumSet.of(
            ReservationStatus.CANCELLED, ReservationStatus.EXPIRED, ReservationStatus.NO_SHOW);

    private final ReservationGroupRepository groupRepository;
    private final ApartmentRepository apartmentRepository;
    private final RatePlanRepository ratePlanRepository;
    private final StayPackageRepository stayPackageRepository;
    private final AppUserRepository appUserRepository;
    private final ReservationService reservationService;
    private final ReservationPricingService pricingService;
    private final AuditLogService auditLogService;
    private final TransactionTemplate transactionTemplate;

    public ReservationGroupService(
            ReservationGroupRepository groupRepository, ApartmentRepository apartmentRepository,
            RatePlanRepository ratePlanRepository, StayPackageRepository stayPackageRepository,
            AppUserRepository appUserRepository, ReservationService reservationService,
            ReservationPricingService pricingService, AuditLogService auditLogService,
            PlatformTransactionManager transactionManager
    ) {
        this.groupRepository = groupRepository;
        this.apartmentRepository = apartmentRepository;
        this.ratePlanRepository = ratePlanRepository;
        this.stayPackageRepository = stayPackageRepository;
        this.appUserRepository = appUserRepository;
        this.reservationService = reservationService;
        this.pricingService = pricingService;
        this.auditLogService = auditLogService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Transactional(readOnly = true)
    public List<ReservationGroupResponse> list(boolean includeClosed) {
        Collection<ReservationGroupStatus> statuses = includeClosed
                ? EnumSet.allOf(ReservationGroupStatus.class)
                : EnumSet.of(ReservationGroupStatus.BLOCKED, ReservationGroupStatus.NEEDS_REVIEW,
                ReservationGroupStatus.CONFIRMED);
        LocalDate after = includeClosed ? LocalDate.of(1970, 1, 1) : LocalDate.now(HOTEL_ZONE).minusDays(1);
        return groupRepository
                .findByStatusInAndCheckOutDateAfterOrderByCheckInDateAscReservationGroupIdAsc(statuses, after)
                .stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public ReservationGroupResponse find(Integer groupId) {
        return toResponse(requireGroup(groupId));
    }

    @Transactional
    public ReservationGroupResponse create(CreateReservationGroupRequest request, String actorEmail) {
        validatePeriod(request.checkInDate(), request.checkOutDate());
        AppUser actor = requireActor(actorEmail);
        ReservationGroup group = new ReservationGroup();
        group.setGroupCode("G" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase(Locale.ROOT));
        group.setName(request.name().trim());
        group.setContactName(request.contactName().trim());
        group.setContactPhone(normalize(request.contactPhone()));
        group.setContactEmail(normalize(request.contactEmail()));
        group.setBookingSource(request.bookingSource() == null ? BookingSource.RECEPTION : request.bookingSource());
        group.setCheckInDate(request.checkInDate());
        group.setCheckOutDate(request.checkOutDate());
        group.setBlockExpiresAt(blockDeadline(request.blockExpiresAt(), request.checkInDate()));
        group.setNote(normalize(request.note()));
        group.setStatus(ReservationGroupStatus.BLOCKED);
        group.setCreatedBy(actor);
        groupRepository.saveAndFlush(group);

        Set<Integer> seen = new HashSet<>();
        List<GroupRoomRequest> ordered = request.rooms().stream()
                .sorted(Comparator.comparing(GroupRoomRequest::apartmentId)).toList();
        for (GroupRoomRequest room : ordered) {
            if (!seen.add(room.apartmentId())) {
                throw new IllegalArgumentException("The same room cannot be added to a group twice.");
            }
            addRoomEntity(group, room);
        }
        groupRepository.flush();
        auditLogService.record(AuditEvent.RESERVATION_GROUP_BLOCKED, actor, null, null, null,
                "Group " + group.getGroupCode() + " blocked " + group.getRooms().size() + " rooms.");
        return toResponse(group);
    }

    @Transactional
    public ReservationGroupResponse addRoom(Integer groupId, GroupRoomRequest request, String actorEmail) {
        ReservationGroup group = lockOpenGroup(groupId);
        if (group.getRooms().stream().anyMatch(room -> room.getApartment().getApartmentId().equals(request.apartmentId()))) {
            throw new IllegalArgumentException("The room is already part of this group.");
        }
        addRoomEntity(group, request);
        groupRepository.flush();
        auditLogService.record(AuditEvent.RESERVATION_GROUP_UPDATED, requireActor(actorEmail), null, null, null,
                "Room added to group " + group.getGroupCode() + ".");
        return toResponse(group);
    }

    @Transactional
    public ReservationGroupResponse removeRoom(Integer groupId, Integer groupRoomId, String actorEmail) {
        ReservationGroup group = lockOpenGroup(groupId);
        ReservationGroupRoom room = group.getRooms().stream()
                .filter(item -> item.getReservationGroupRoomId().equals(groupRoomId)).findFirst()
                .orElseThrow(() -> new EntityNotFoundException("Room is not part of this group."));
        if (group.getRooms().size() == 1) {
            throw new DomainConflictException("A group needs at least one room. Release the block instead.");
        }
        group.getRooms().remove(room);
        groupRepository.flush();
        auditLogService.record(AuditEvent.RESERVATION_GROUP_UPDATED, requireActor(actorEmail), null,
                room.getApartment(), null, "Room removed from group " + group.getGroupCode() + ".");
        return toResponse(group);
    }

    @Transactional(readOnly = true)
    public ReservationGroupQuoteResponse quote(Integer groupId, BigDecimal depositPerRoom) {
        ReservationGroup group = requireGroup(groupId);
        List<ReservationGroupQuoteResponse.RoomQuote> quotes = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        boolean allAvailable = true;
        for (ReservationGroupRoom room : group.getRooms()) {
            try {
                ReservationPricingResponse pricing = reservationService.quote(
                        roomRequest(group, room, depositPerRoom, null), group.getReservationGroupId());
                quotes.add(new ReservationGroupQuoteResponse.RoomQuote(room.getApartment().getApartmentId(),
                        room.getApartment().getName(), true, pricing, null));
                total = total.add(pricing.totalDue());
            } catch (DomainConflictException | IllegalArgumentException ex) {
                allAvailable = false;
                quotes.add(new ReservationGroupQuoteResponse.RoomQuote(room.getApartment().getApartmentId(),
                        room.getApartment().getName(), false, null, ex.getMessage()));
            }
        }
        return new ReservationGroupQuoteResponse(groupId, quotes, total, allAvailable);
    }

    /**
     * Confirms every room in one transaction. If any room is unavailable, nothing is
     * created and the group is marked {@link ReservationGroupStatus#NEEDS_REVIEW}.
     */
    public ReservationGroupResponse confirm(Integer groupId, ConfirmReservationGroupRequest request, String actorEmail) {
        try {
            return transactionTemplate.execute(status -> doConfirm(groupId, request, actorEmail));
        } catch (DomainConflictException ex) {
            if (ex.getCode() != ApiErrorCode.RESERVATION_UNAVAILABLE) {
                throw ex;
            }
            return markForReview(groupId, ex.getMessage(), actorEmail);
        } catch (DataIntegrityViolationException ex) {
            return markForReview(groupId, "A room was taken while the group was being confirmed.", actorEmail);
        }
    }

    private ReservationGroupResponse doConfirm(Integer groupId, ConfirmReservationGroupRequest request, String actorEmail) {
        ReservationGroup group = lockOpenGroup(groupId);
        if (request.expectedVersion() != null && !Objects.equals(group.getVersion(), request.expectedVersion())) {
            throw new DomainConflictException("The group was changed by another agent. Reload before confirming.");
        }
        AppUser actor = requireActor(actorEmail);
        List<ReservationGroupRoom> rooms = group.getRooms().stream()
                .sorted(Comparator.comparing(room -> room.getApartment().getApartmentId())).toList();
        List<String> unavailable = rooms.stream()
                .filter(room -> !reservationService.isBookable(room.getApartment().getApartmentId(),
                        group.getCheckInDate(), group.getCheckOutDate(), group.getReservationGroupId()))
                .map(room -> room.getApartment().getName()).toList();
        if (!unavailable.isEmpty()) {
            String reason = "No longer available: " + String.join(", ", unavailable) + ".";
            group.setStatus(ReservationGroupStatus.NEEDS_REVIEW);
            group.setReviewReason(reason.substring(0, Math.min(reason.length(), 500)));
            groupRepository.flush();
            auditLogService.record(AuditEvent.RESERVATION_GROUP_REVIEW, actor, null, null, null,
                    "Group " + group.getGroupCode() + " returned for review. " + reason);
            return toResponse(group);
        }
        if (request.expectedTotal() != null) {
            BigDecimal total = BigDecimal.ZERO;
            for (ReservationGroupRoom room : rooms) {
                total = total.add(reservationService.quote(
                        roomRequest(group, room, request.depositPerRoom(), request.depositDueAt()),
                        group.getReservationGroupId()).totalDue());
            }
            if (total.compareTo(request.expectedTotal()) != 0) {
                throw new DomainConflictException(ApiErrorCode.RESERVATION_PRICE_CHANGED,
                        "The group price changed. Request a new quote before confirming.");
            }
        }
        for (ReservationGroupRoom room : rooms) {
            Reservation reservation = reservationService.createEntity(
                    roomRequest(group, room, request.depositPerRoom(), request.depositDueAt()), actorEmail, group);
            room.setReservation(reservation);
        }
        group.setStatus(ReservationGroupStatus.CONFIRMED);
        group.setBlockExpiresAt(null);
        group.setReviewReason(null);
        groupRepository.flush();
        auditLogService.record(AuditEvent.RESERVATION_GROUP_CONFIRMED, actor, null, null, null,
                "Group " + group.getGroupCode() + " confirmed with " + rooms.size() + " reservations.");
        return toResponse(group);
    }

    private ReservationGroupResponse markForReview(Integer groupId, String reason, String actorEmail) {
        return transactionTemplate.execute(status -> {
            ReservationGroup group = groupRepository.findByIdForUpdate(groupId)
                    .orElseThrow(() -> new EntityNotFoundException("Reservation group not found."));
            if (group.getStatus().holdsRooms()) {
                group.setStatus(ReservationGroupStatus.NEEDS_REVIEW);
                group.setReviewReason(reason.substring(0, Math.min(reason.length(), 500)));
                groupRepository.flush();
                auditLogService.record(AuditEvent.RESERVATION_GROUP_REVIEW, requireActor(actorEmail), null, null,
                        null, "Group " + group.getGroupCode() + " returned for review. " + reason);
            }
            return toResponse(group);
        });
    }

    @Transactional
    public ReservationGroupResponse release(Integer groupId, ReleaseReservationGroupRequest request, String actorEmail) {
        ReservationGroup group = lockOpenGroup(groupId);
        group.setStatus(ReservationGroupStatus.RELEASED);
        group.setReviewReason(request.reason().trim());
        groupRepository.flush();
        auditLogService.record(AuditEvent.RESERVATION_GROUP_RELEASED, requireActor(actorEmail), null, null, null,
                "Group " + group.getGroupCode() + " released. " + request.reason().trim());
        return toResponse(group);
    }

    /** Frees rooms of groups whose block deadline passed without confirmation. */
    @Scheduled(fixedDelayString = "${bluestars.reservations.group-sweep-ms:60000}")
    @Transactional
    public int releaseExpiredBlocks() {
        List<ReservationGroup> expired = groupRepository.findExpiredBlocks(Instant.now(), PageRequest.of(0, 50));
        for (ReservationGroup group : expired) {
            group.setStatus(ReservationGroupStatus.RELEASED);
            group.setReviewReason("Block deadline expired.");
        }
        groupRepository.flush();
        return expired.size();
    }

    private void addRoomEntity(ReservationGroup group, GroupRoomRequest request) {
        Apartment apartment = apartmentRepository.findByIdForUpdate(request.apartmentId())
                .orElseThrow(() -> new EntityNotFoundException("Apartment not found."));
        if (!apartment.isActive() || !apartment.getType().isActive()) {
            throw new DomainConflictException("Room " + apartment.getName() + " is inactive.");
        }
        if (request.adultCount() + request.childCount() > apartment.getType().getCapacity()) {
            throw new DomainConflictException("Guest count exceeds the capacity of room " + apartment.getName() + ".");
        }
        if (!reservationService.isBookable(apartment.getApartmentId(), group.getCheckInDate(),
                group.getCheckOutDate(), group.getReservationGroupId())) {
            throw new DomainConflictException(ApiErrorCode.RESERVATION_UNAVAILABLE,
                    "Room " + apartment.getName() + " is not available for the group stay.");
        }
        RatePlan ratePlan = ratePlanRepository.findById(request.ratePlanId())
                .orElseThrow(() -> new EntityNotFoundException("Rate plan not found."));
        if (!ratePlan.isActive()) {
            throw new DomainConflictException("The selected rate plan is inactive.");
        }
        StayPackage stayPackage = null;
        if (request.stayPackageId() != null) {
            stayPackage = stayPackageRepository.findById(request.stayPackageId())
                    .orElseThrow(() -> new EntityNotFoundException("Stay package not found."));
            if (!stayPackage.isActive()) {
                throw new DomainConflictException("The selected stay package is inactive.");
            }
        }
        ReservationGroupRoom room = new ReservationGroupRoom();
        room.setGroup(group);
        room.setApartment(apartment);
        room.setAdultCount(request.adultCount());
        room.setChildCount(request.childCount());
        room.setRatePlan(ratePlan);
        room.setStayPackage(stayPackage);
        group.getRooms().add(room);
    }

    private CreateReservationRequest roomRequest(ReservationGroup group, ReservationGroupRoom room,
                                                 BigDecimal depositPerRoom, Instant depositDueAt) {
        BigDecimal deposit = depositPerRoom == null || depositPerRoom.signum() == 0 ? null : depositPerRoom;
        BookingContactRequest contact = new BookingContactRequest(group.getBookingSource(), group.getContactName(),
                group.getContactPhone(), group.getContactEmail(), group.getName(), null, null, null,
                "Group " + group.getGroupCode(), null);
        return new CreateReservationRequest(room.getApartment().getApartmentId(), group.getCheckInDate(),
                group.getCheckOutDate(), room.getAdultCount(), room.getChildCount(), null,
                room.getRatePlan().getRatePlanId(),
                room.getStayPackage() == null ? null : room.getStayPackage().getStayPackageId(),
                null, null, List.of(), deposit, group.getNote(), null, contact,
                deposit == null ? null : depositDueAt, null);
    }

    private static Instant blockDeadline(Instant requested, LocalDate checkIn) {
        Instant now = Instant.now();
        Instant latest = checkIn.plusDays(1).atStartOfDay(HOTEL_ZONE).toInstant();
        Instant fallback = now.plus(DEFAULT_BLOCK);
        Instant deadline = requested != null ? requested : (fallback.isBefore(latest) ? fallback : latest);
        if (!deadline.isAfter(now) || deadline.isAfter(latest)) {
            throw new IllegalArgumentException("The block must end after now and no later than the arrival day.");
        }
        return deadline;
    }

    private ReservationGroup lockOpenGroup(Integer groupId) {
        ReservationGroup group = groupRepository.findByIdForUpdate(groupId)
                .orElseThrow(() -> new EntityNotFoundException("Reservation group not found."));
        if (!group.getStatus().holdsRooms()) {
            throw new DomainConflictException("Only an open group block can be changed.");
        }
        if (!group.getBlockExpiresAt().isAfter(Instant.now())) {
            throw new DomainConflictException("The group block has expired.");
        }
        return group;
    }

    private ReservationGroup requireGroup(Integer groupId) {
        return groupRepository.findById(groupId)
                .orElseThrow(() -> new EntityNotFoundException("Reservation group not found."));
    }

    private AppUser requireActor(String email) {
        return appUserRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new EntityNotFoundException("Authenticated user not found."));
    }

    private ReservationGroupResponse toResponse(ReservationGroup group) {
        boolean open = group.getStatus().holdsRooms();
        BigDecimal total = null;
        List<ReservationGroupRoomResponse> rooms = new ArrayList<>();
        int guests = 0;
        for (ReservationGroupRoom room : group.getRooms()) {
            Apartment apartment = room.getApartment();
            Reservation reservation = room.getReservation();
            BigDecimal roomTotal = null;
            if (reservation != null && !CLOSED.contains(reservation.getStatus())) {
                roomTotal = pricingService.totalDue(reservation);
                total = (total == null ? BigDecimal.ZERO : total).add(roomTotal);
            }
            boolean available = !open || reservationService.isBookable(apartment.getApartmentId(),
                    group.getCheckInDate(), group.getCheckOutDate(), group.getReservationGroupId());
            guests += room.getAdultCount() + room.getChildCount();
            rooms.add(new ReservationGroupRoomResponse(room.getReservationGroupRoomId(), apartment.getApartmentId(),
                    apartment.getName(), apartment.getType().getName(), apartment.getType().getCapacity(),
                    room.getAdultCount(), room.getChildCount(), room.getRatePlan().getRatePlanId(),
                    room.getRatePlan().getName(),
                    room.getStayPackage() == null ? null : room.getStayPackage().getStayPackageId(),
                    room.getStayPackage() == null ? null : room.getStayPackage().getName(),
                    reservation == null ? null : reservation.getReservationId(),
                    reservation == null ? null : reservation.getConfirmationCode(),
                    reservation == null ? null : reservation.getStatus(), roomTotal, available));
        }
        return new ReservationGroupResponse(group.getReservationGroupId(), group.getGroupCode(), group.getName(),
                group.getContactName(), group.getContactPhone(), group.getContactEmail(), group.getBookingSource(),
                group.getCheckInDate(), group.getCheckOutDate(),
                ChronoUnit.DAYS.between(group.getCheckInDate(), group.getCheckOutDate()), group.getStatus(),
                group.getBlockExpiresAt(), group.getNote(), group.getReviewReason(), rooms.size(), guests, total,
                rooms, group.getVersion(), group.getCreatedAt());
    }

    private static void validatePeriod(LocalDate checkIn, LocalDate checkOut) {
        if (checkIn == null || checkOut == null || !checkIn.isBefore(checkOut)) {
            throw new IllegalArgumentException("Check-in date must be before check-out date.");
        }
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
