import { ReservationAvailabilityFilters, reservationWorkflowService } from "@/src/api/services/reservationWorkflowService";
import { reservationWaitlistService, waitlistQueryKey } from "@/src/api/services/reservationWaitlistService";
import { Icon } from "@/src/components/atoms/Icon/Icon";
import DateTimePicker from "@/src/components/organisms/DateTimePicker/DateTimePicker";
import { EmptyOrErrorState, FilterChip, PrimaryButton } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import {
  formatDateKey,
  formatMoney,
  getLocalDateKey,
  getNights,
  isStayPeriodValid,
  isValidDecimalAmount,
  normalizeDecimalInput,
} from "@/src/components/screens/ReservationWorkflowScreen/reservationWorkflowHelpers";
import { useApartmentTypes } from "@/src/hooks/useApartmentCatalog";
import { useBookingCatalog, useCreateReservation, useReservationAvailability } from "@/src/hooks/useReservationWorkflows";
import { useTheme } from "@/src/providers/ThemeProvider";
import { AvailableApartment, BookingContact, ExtraService, RatePlan, ReservationCreateRequest, ReservationOffer, ReservationPricing, StayPackage } from "@/src/types/types";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { isAxiosError } from "axios";
import { router, useLocalSearchParams } from "expo-router";
import { useEffect, useMemo, useRef, useState } from "react";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { Calendar } from "react-native-calendars";
import { SafeAreaView } from "react-native-safe-area-context";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { parsePositiveId } from "@/src/util/idParams";
import { reservationOfferService, reservationSalesQueryKeys } from "@/src/api/services/reservationSalesService";
import { ReservationContactFields } from "./ReservationContactFields";
import { ReservationPriceBreakdown } from "./ReservationPriceBreakdown";
import { canConfirmWithQuote, extrasKey, orderSelectedExtras, selectedExtrasAvailable } from "./bookingQuotePolicy";
import { BookingField, BookingFieldErrorsProvider, BookingInput, firstOnScreen, quantityField, serverField, useBookingFieldErrors } from "./bookingFieldErrors";

type FormStep = 1 | 2 | 3;
type DateField = "checkIn" | "checkOut";

export default function ReservationCreateScreen() {
  const params = useLocalSearchParams<{
    waitlistId?: string; mode?: string; offerId?: string; arrival?: string; departure?: string; adults?: string; children?: string;
  }>();
  const waitlistId = parsePositiveId(params.waitlistId);
  const offerId = parsePositiveId(params.offerId);
  const offerMode = params.mode === "offer" || offerId !== null;
  const queryClient = useQueryClient();
  const { Colors } = useTheme();
  const { t, i18n } = useTranslation();
  const today = getLocalDateKey();
  const [step, setStep] = useState<FormStep>(1);
  const [dateField, setDateField] = useState<DateField>("checkIn");
  const [checkInDate, setCheckInDate] = useState(params.arrival ?? "");
  const [checkOutDate, setCheckOutDate] = useState(params.departure ?? "");
  const [adultCountText, setAdultCountText] = useState(params.adults ?? "1");
  const [childCountText, setChildCountText] = useState(params.children ?? "0");
  const [apartmentTypeId, setApartmentTypeId] = useState<number>();
  const [selectedApartment, setSelectedApartment] = useState<AvailableApartment>();
  const [nightlyRate, setNightlyRate] = useState("");
  const [ratePlanId, setRatePlanId] = useState<number>();
  const [stayPackageId, setStayPackageId] = useState<number>();
  const [selectedExtraServiceIds, setSelectedExtraServiceIds] = useState<number[]>([]);
  const [extraQuantities, setExtraQuantities] = useState<Record<number, string>>({});
  const [promotionCode, setPromotionCode] = useState("");
  const [voucherCode, setVoucherCode] = useState("");
  const [depositRequired, setDepositRequired] = useState("");
  const [depositDeadline, setDepositDeadline] = useState<Date>();
  const [note, setNote] = useState("");
  const [contact, setContact] = useState<BookingContact>({ source: "RECEPTION", holderName: "" });
  const [formError, setFormError] = useState("");
  const scrollRef = useRef<ScrollView>(null);
  const contentRef = useRef<View>(null);
  // Once the user edits the field the message points at, the copy next to the button goes too.
  const fieldErrors = useBookingFieldErrors(scrollRef, contentRef, () => setFormError(""));
  /** A field-level problem: message under the field and next to the button, focus on the field. */
  const fail = (field: BookingField, message: string): null => {
    setFormError(message);
    fieldErrors.show(field, message);
    return null;
  };
  /** `extras` are the services and quantities the price was calculated for, exactly as they were sent. */
  const [acceptedQuote, setAcceptedQuote] = useState<{ key: string; price: ReservationPricing; extras: string }>();
  const [loadedWaitlistId, setLoadedWaitlistId] = useState<number>();
  const waitlist = useQuery({
    queryKey: [...waitlistQueryKey, "detail", waitlistId],
    queryFn: () => reservationWaitlistService.find(waitlistId!),
    enabled: waitlistId !== null,
  });
  useEffect(() => {
    const entry = waitlist.data;
    if (!entry || entry.id === loadedWaitlistId || entry.closedAt || entry.checkInDate < getLocalDateKey()) {
      return;
    }
    setCheckInDate(entry.checkInDate);
    setCheckOutDate(entry.checkOutDate);
    setAdultCountText(String(entry.adultCount));
    setChildCountText(String(entry.childCount));
    setContact({
      source: "RECEPTION",
      holderName: entry.contactName,
      phone: entry.phone ?? undefined,
      email: entry.email ?? undefined,
      specialRequests: entry.note ?? undefined,
    });
    setLoadedWaitlistId(entry.id);
    setStep(2);
  }, [loadedWaitlistId, waitlist.data]);

  const adultCount = Number(adultCountText);
  const childCount = Number(childCountText);
  const guestCount = adultCount + childCount;
  const hasValidGuests = Number.isInteger(adultCount) && adultCount > 0
    && Number.isInteger(childCount) && childCount >= 0 && guestCount > 0;
  const hasValidDates = isStayPeriodValid(checkInDate, checkOutDate);
  const isPastCheckIn = Boolean(checkInDate) && checkInDate < today;
  const availabilityFilters = useMemo<Omit<ReservationAvailabilityFilters, "page">>(
    () => ({
      checkInDate,
      checkOutDate,
      guestCount: hasValidGuests ? guestCount : 1,
      size: 20,
      sort: "name,asc",
      ...(apartmentTypeId ? { apartmentTypeId } : {}),
    }),
    [apartmentTypeId, checkInDate, checkOutDate, guestCount, hasValidGuests]
  );
  const availability = useReservationAvailability(availabilityFilters, hasValidDates && !isPastCheckIn && hasValidGuests);
  const apartmentTypes = useApartmentTypes();
  const bookingCatalog = useBookingCatalog();
  // Selected services in the order the form shows them (catalogue order), not the order they were ticked.
  // A selected service missing from the catalogue is kept at the end, never dropped silently: the request then
  // still matches what was calculated, and the server rejects it if it was deactivated.
  const catalogExtraServiceIds = useMemo(() => (bookingCatalog.data?.extraServices ?? [])
    .map((service) => service.extraServiceId), [bookingCatalog.data?.extraServices]);
  const orderedExtraServiceIds = useMemo(() => orderSelectedExtras(catalogExtraServiceIds, selectedExtraServiceIds),
    [catalogExtraServiceIds, selectedExtraServiceIds]);
  const loadedCatalogIds = bookingCatalog.data ? catalogExtraServiceIds : undefined;
  // Names of services seen in earlier catalogue responses, so a service that disappears can still be named.
  const knownExtraServiceNames = useRef(new Map<number, string>());
  const [removedExtrasNotice, setRemovedExtrasNotice] = useState("");
  useEffect(() => {
    const services = bookingCatalog.data?.extraServices;
    if (!services) return;
    services.forEach((service) => knownExtraServiceNames.current.set(service.extraServiceId, service.name));
    const available = new Set(services.map((service) => service.extraServiceId));
    const removed = selectedExtraServiceIds.filter((id) => !available.has(id));
    if (removed.length === 0) return;
    // A manager deactivated a selected service: drop it, discard the old calculation and say which one went.
    setSelectedExtraServiceIds((current) => current.filter((id) => available.has(id)));
    setExtraQuantities((current) => Object.fromEntries(Object.entries(current).filter(([id]) => available.has(Number(id)))));
    setAcceptedQuote(undefined);
    const names = removed.map((id) => knownExtraServiceNames.current.get(id) ?? `#${id}`).join(", ");
    const message = t("reservationWorkflow.booking.extrasRemoved", { names });
    setRemovedExtrasNotice(message);
    setFormError(message);
  }, [bookingCatalog.data?.extraServices, selectedExtraServiceIds, t]);
  const createReservation = useCreateReservation();
  const quoteReservation = useMutation({ mutationFn: reservationWorkflowService.quote });
  const createOffer = useMutation({ mutationFn: reservationOfferService.create });
  const addOfferOption = useMutation({ mutationFn: reservationOfferService.addOption });
  const existingOffer = useQuery({
    queryKey: reservationSalesQueryKeys.offer(offerId ?? 0),
    queryFn: () => reservationOfferService.find(offerId!),
    enabled: offerId !== null,
  });
  const [loadedOfferId, setLoadedOfferId] = useState<number>();
  useEffect(() => {
    const offer = existingOffer.data;
    if (!offer || offer.offerId === loadedOfferId) {
      return;
    }
    setContact({ source: offer.bookingSource, holderName: offer.guestName,
      email: offer.guestEmail ?? undefined, phone: offer.guestPhone ?? undefined });
    setLoadedOfferId(offer.offerId);
  }, [existingOffer.data, loadedOfferId]);
  const normalizedNightlyRate = normalizeDecimalInput(nightlyRate);
  const normalizedDepositRequired = normalizeDecimalInput(depositRequired);
  const hasCustomRate = normalizedNightlyRate.length > 0;
  const hasDepositRequired = normalizedDepositRequired.length > 0;
  const quoteKey = JSON.stringify([selectedApartment?.apartmentId, checkInDate, checkOutDate, adultCount, childCount,
    normalizedNightlyRate, ratePlanId, stayPackageId, selectedExtraServiceIds, extraQuantities, promotionCode, voucherCode,
    normalizedDepositRequired, depositDeadline, note, contact, waitlistId]);
  // A calculation stops counting as soon as a selected service leaves the catalogue, even before the
  // effect below removes it, so confirmation is blocked in that render too.
  const reviewedPrice = acceptedQuote?.key === quoteKey && selectedExtrasAvailable(loadedCatalogIds, selectedExtraServiceIds)
    ? acceptedQuote.price : undefined;
  const quoteConfirms = (request: { extraServices?: { extraServiceId: number; quantity: number }[] }) => canConfirmWithQuote({
    quote: acceptedQuote, currentKey: quoteKey, requestExtras: request.extraServices,
    catalogIds: loadedCatalogIds, selectedIds: selectedExtraServiceIds,
  });

  useEffect(() => {
    setSelectedApartment(undefined);
  }, [adultCount, apartmentTypeId, checkInDate, checkOutDate, childCount]);

  useEffect(() => {
    if (!ratePlanId && bookingCatalog.data?.ratePlans.length) {
      setRatePlanId(bookingCatalog.data.ratePlans[0].ratePlanId);
    }
  }, [bookingCatalog.data?.ratePlans, ratePlanId]);

  const validateStay = () => {
    if (isPastCheckIn) {
      setFormError(t("reservationWorkflow.validation.pastCheckIn"));
      return false;
    }
    if (!hasValidDates) {
      setFormError(t("reservationWorkflow.validation.period"));
      return false;
    }
    if (!hasValidGuests) {
      setFormError(t("reservationWorkflow.validation.guests"));
      return false;
    }
    setFormError("");
    return true;
  };

  const selectDate = (dateString: string) => {
    if (dateField === "checkIn") {
      setCheckInDate(dateString);
      if (!checkOutDate || !isStayPeriodValid(dateString, checkOutDate)) {
        setCheckOutDate("");
        setDateField("checkOut");
      }
      return;
    }

    if (checkInDate && isStayPeriodValid(checkInDate, dateString)) {
      setCheckOutDate(dateString);
    } else {
      setFormError(t("reservationWorkflow.validation.period"));
    }
  };

  const continueToAvailability = () => {
    if (validateStay()) {
      setStep(2);
    }
  };

  const handleConflict = (error: unknown) => {
    const code = isAxiosError(error) ? error.response?.data?.code : undefined;
    switch (code) {
      case "RESERVATION_UNAVAILABLE":
        setStep(2);
        setSelectedApartment(undefined);
        setFormError(t("reservationWorkflow.errors.availabilityChanged"));
        void availability.refetch();
        break;
      case "RESERVATION_PRICE_CHANGED":
        setFormError(t("reservationWorkflow.booking.priceChanged"));
        break;
      case "RESERVATION_PROMOTION_INVALID":
        fail("promotionCode", t("reservationWorkflow.booking.promotionInvalid"));
        break;
      case "RESERVATION_VOUCHER_INVALID":
        fail("voucherCode", t("reservationWorkflow.booking.voucherInvalid"));
        break;
      case "RESERVATION_DEPOSIT_EXCEEDS_TOTAL":
        fail("deposit", t("reservationWorkflow.booking.depositExceedsTotal"));
        break;
      default: {
        const serverMessage: string = isAxiosError(error) ? error.response?.data?.message ?? "" : "";
        if (/extra service is inactive/i.test(serverMessage)) {
          // Deactivated while this form was open: reload the catalogue, which drops the service and explains why.
          void bookingCatalog.refetch().then((result) => {
            const active = new Set((result.data?.extraServices ?? []).map((service) => service.extraServiceId));
            if (selectedExtraServiceIds.every((id) => active.has(id))) {
              setFormError(getUserFacingErrorMessage(error, t("reservationWorkflow.errors.create")));
            }
          });
          break;
        }
        // A rejected field from server validation is shown on that field, the first one on screen first.
        const violations: { field?: string }[] = isAxiosError(error) ? error.response?.data?.violations ?? [] : [];
        const fields = violations.map((violation) => serverField(violation.field, orderedExtraServiceIds))
          .filter((field): field is BookingField => Boolean(field));
        const first = firstOnScreen(fields, orderedExtraServiceIds);
        if (first) {
          fail(first, t("reservationWorkflow.booking.fieldRejected"));
        } else {
          setFormError(getUserFacingErrorMessage(error, t("reservationWorkflow.errors.create")));
        }
      }
    }
    setAcceptedQuote(undefined);
  };

  const buildRequest = (): ReservationCreateRequest | null => {
    if (!selectedApartment) {
      setFormError(t("reservationWorkflow.validation.chooseApartment"));
      return null;
    }
    if (!ratePlanId) {
      setFormError(t("reservationWorkflow.validation.ratePlan"));
      return null;
    }
    if (hasCustomRate && !isValidDecimalAmount(normalizedNightlyRate)) {
      return fail("nightlyRate", t("reservationWorkflow.validation.nightlyRate"));
    }
    if (hasDepositRequired && (!isValidDecimalAmount(normalizedDepositRequired) || Number(normalizedDepositRequired) <= 0)) {
      return fail("deposit", t("reservationWorkflow.validation.deposit"));
    }
    if (note.length > 256) {
      return fail("note", t("reservationWorkflow.validation.note"));
    }
    if (!contact.holderName.trim()) {
      return fail("holderName", t("reservationWorkflow.booking.contactRequired"));
    }
    if (contact.source !== "WALK_IN" && !contact.phone?.trim() && !contact.email?.trim()) {
      return fail("phone", t("reservationWorkflow.booking.contactRequired"));
    }
    if (contact.email?.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(contact.email.trim())) {
      return fail("email", t("reservationWorkflow.booking.invalidEmail"));
    }
    if ((contact.source === "BOOKING_COM" || contact.source === "EXPEDIA") && !contact.externalReference?.trim()) {
      return fail("externalReference", t("reservationWorkflow.booking.referenceRequired"));
    }
    const invalidTime = (value?: string) => Boolean(value) && !/^([01]\d|2[0-3]):[0-5]\d$/.test(value ?? "");
    if (invalidTime(contact.expectedArrival)) {
      return fail("expectedArrival", t("reservationWorkflow.booking.invalidTime"));
    }
    if (invalidTime(contact.expectedDeparture)) {
      return fail("expectedDeparture", t("reservationWorkflow.booking.invalidTime"));
    }
    if (hasCustomRate && !contact.rateOverrideReason?.trim()) {
      return fail("rateOverrideReason", t("reservationWorkflow.booking.overrideReasonRequired"));
    }

    const extraServices = orderedExtraServiceIds.map((extraServiceId) => ({
      extraServiceId,
      quantity: Number(extraQuantities[extraServiceId] ?? "1"),
    }));
    const invalidQuantity = extraServices.find(({ quantity }) => !Number.isInteger(quantity) || quantity <= 0);
    if (invalidQuantity) {
      return fail(quantityField(invalidQuantity.extraServiceId), t("reservationWorkflow.booking.invalidQuantity"));
    }
    const request: ReservationCreateRequest = {
      apartmentId: selectedApartment.apartmentId,
      checkInDate,
      checkOutDate,
      adultCount,
      childCount,
      ratePlanId,
      ...(hasCustomRate ? { nightlyRate: normalizedNightlyRate } : {}),
      ...(stayPackageId ? { stayPackageId } : {}),
      ...(promotionCode.trim() ? { promotionCode: promotionCode.trim().toUpperCase() } : {}),
      ...(voucherCode.trim() ? { voucherCode: voucherCode.trim().toUpperCase() } : {}),
      extraServices,
      ...(waitlistId ? { waitlistId } : {}),
      ...(hasDepositRequired ? { depositRequired: normalizedDepositRequired } : {}),
      ...(hasDepositRequired && depositDeadline ? { depositDueAt: depositDeadline.toISOString() } : {}),
      ...(note.trim() ? { note: note.trim() } : {}),
      contact: {
        ...contact,
        email: contact.email?.trim(),
        expectedArrival: contact.expectedArrival || undefined,
        expectedDeparture: contact.expectedDeparture || undefined,
      },
    };
    return request;
  };

  const submit = (confirm: boolean) => {
    fieldErrors.reset();
    const request = buildRequest();
    if (!request) {
      return;
    }
    setFormError("");
    // Confirm only what was calculated: the services in the request must be exactly the quoted ones.
    if (!confirm || !reviewedPrice || !quoteConfirms(request)) {
      setAcceptedQuote(undefined);
      quoteReservation.mutate(request, {
        onSuccess: (price) => {
          setAcceptedQuote({ key: quoteKey, price, extras: extrasKey(request.extraServices) });
          setRemovedExtrasNotice("");
        },
        onError: handleConflict,
      });
      return;
    }
    createReservation.mutate({
      ...request,
      expectedTotal: reviewedPrice.totalDue.toFixed(2),
      depositDueAt: reviewedPrice.depositDueAt ?? undefined,
    }, {
      onSuccess: (reservation) => {
        if (waitlistId) void queryClient.invalidateQueries({ queryKey: waitlistQueryKey });
        router.replace({ pathname: "/(home)/reservations/[id]", params: { id: String(reservation.reservationId) } });
      },
      onError: handleConflict,
    });
  };

  const offerLabel = () => bookingCatalog.data?.ratePlans.find((plan) => plan.ratePlanId === ratePlanId)?.name;

  const saveOffer = () => {
    const request = buildRequest();
    if (!request) {
      return;
    }
    if (!reviewedPrice || !quoteConfirms(request)) {
      submit(false);
      return;
    }
    setFormError("");
    const onSuccess = (offer: ReservationOffer) => {
      void queryClient.invalidateQueries({ queryKey: reservationSalesQueryKeys.offers });
      router.replace({ pathname: "/(home)/reservations/offers/[offerId]", params: { offerId: String(offer.offerId) } });
    };
    const booking = { ...request, depositDueAt: undefined, expectedTotal: undefined };
    if (offerId) {
      addOfferOption.mutate({ offerId, label: offerLabel(), booking }, { onSuccess, onError: handleConflict });
      return;
    }
    const arrivalEnd = new Date(`${checkInDate}T23:59:00`);
    const threeDays = new Date(Date.now() + 3 * 86_400_000);
    createOffer.mutate({
      guestName: contact.holderName.trim(),
      guestEmail: contact.email?.trim() || undefined,
      guestPhone: contact.phone?.trim() || undefined,
      bookingSource: contact.source,
      validUntil: (threeDays < arrivalEnd ? threeDays : arrivalEnd).toISOString(),
      options: [{ label: offerLabel(), booking }],
    }, { onSuccess, onError: handleConflict });
  };

  return (
    <SafeAreaView edges={["bottom"]} style={[styles.screen, { backgroundColor: Colors.screenBackground }]}>
      <KeyboardAvoidingView behavior={Platform.select({ ios: "padding", default: undefined })} style={styles.screen}>
        <BookingFieldErrorsProvider value={fieldErrors.value}>
        <ScrollView ref={scrollRef} contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled" showsVerticalScrollIndicator={false}>
          <View ref={contentRef} collapsable={false} style={styles.contentInner}>
          <Text style={[styles.title, { color: Colors.textPrimary }]}>
            {offerId ? t("reservationSales.offers.addOptionTitle", { code: existingOffer.data?.offerCode ?? "" })
              : offerMode ? t("reservationSales.offers.newTitle") : t("reservationWorkflow.create.title")}
          </Text>
          <Text style={[styles.subtitle, { color: Colors.textSecondary }]}>
            {offerMode ? t("reservationSales.offers.createHint") : t("reservationWorkflow.create.subtitle")}
          </Text>
          <StepIndicator currentStep={step} />
          {formError && step !== 3 ? <View style={[styles.errorBox, { borderColor: Colors.error }]}><Icon name="CircleAlert" size={18} color={Colors.error} /><Text style={{ color: Colors.error, flex: 1 }}>{formError}</Text></View> : null}
          {waitlistId && !loadedWaitlistId && waitlist.isPending
            ? <ActivityIndicator color={Colors.primary} /> : null}
          {waitlistId && !loadedWaitlistId && !waitlist.isPending
            ? <Text accessibilityRole="alert" style={{ color: Colors.error }}>
                {t("reservationWorkflow.waitlist.unavailable")}
              </Text> : null}
          {step === 1 && !waitlistId ? (
            <StayStep
              checkInDate={checkInDate}
              checkOutDate={checkOutDate}
              adultCountText={adultCountText}
              childCountText={childCountText}
              apartmentTypeId={apartmentTypeId}
              dateField={dateField}
              today={today}
              onDateFieldChange={setDateField}
              onDateSelect={selectDate}
              onCheckInChange={setCheckInDate}
              onCheckOutChange={setCheckOutDate}
              onAdultCountChange={setAdultCountText}
              onChildCountChange={setChildCountText}
              onTypeChange={setApartmentTypeId}
              apartmentTypes={apartmentTypes.data?.content ?? []}
              typesLoading={apartmentTypes.isPending}
              onContinue={continueToAvailability}
            />
          ) : null}
          {step === 2 ? (
            <AvailabilityStep
              apartments={availability.apartments}
              selectedApartmentId={selectedApartment?.apartmentId}
              isLoading={availability.isPending}
              isError={availability.isError}
              hasNextPage={availability.hasNextPage}
              isLoadingMore={availability.isFetchingNextPage}
              onRetry={() => void availability.refetch()}
              onLoadMore={() => void availability.fetchNextPage()}
              onSelect={setSelectedApartment}
              onBack={() => waitlistId ? router.back() : setStep(1)}
              onJoinWaitlist={waitlistId ? undefined : () => router.push({
                pathname: "/(home)/reservations/waitlist",
                params: { arrival: checkInDate, departure: checkOutDate, adults: adultCountText, children: childCountText },
              })}
              onContinue={() => selectedApartment && setStep(3)}
            />
          ) : null}
          {step === 3 && selectedApartment ? (
            <ConfirmationStep
              apartment={selectedApartment}
              checkInDate={checkInDate}
              checkOutDate={checkOutDate}
              adultCount={adultCount}
              childCount={childCount}
              nightlyRate={nightlyRate}
              ratePlans={bookingCatalog.data?.ratePlans ?? []}
              selectedRatePlanId={ratePlanId}
              onRatePlanChange={setRatePlanId}
              stayPackages={bookingCatalog.data?.stayPackages ?? []}
              selectedStayPackageId={stayPackageId}
              onStayPackageChange={setStayPackageId}
              extraServices={bookingCatalog.data?.extraServices ?? []}
              selectedExtraServiceIds={selectedExtraServiceIds}
              extraQuantities={extraQuantities}
              onExtraQuantityChange={(id, quantity) => setExtraQuantities((current) => ({ ...current, [id]: quantity }))}
              onToggleExtraService={(id) => setSelectedExtraServiceIds((current) =>
                current.includes(id) ? current.filter((value) => value !== id) : [...current, id]
              )}
              promotionCode={promotionCode}
              voucherCode={voucherCode}
              depositRequired={depositRequired}
              depositDeadline={depositDeadline}
              onDepositDeadlineChange={setDepositDeadline}
              note={note}
              locale={i18n.language}
              isSubmitting={createReservation.isPending || quoteReservation.isPending || createOffer.isPending || addOfferOption.isPending}
              offerMode={offerMode}
              onSaveOffer={saveOffer}
              offerActionLabel={offerId ? t("reservationSales.offers.saveAsOption") : t("reservationSales.offers.saveAsOffer")}
              contactFields={<ReservationContactFields value={contact} onChange={setContact} customRate={hasCustomRate} />}
              removedExtrasNotice={removedExtrasNotice}
              reviewedPrice={reviewedPrice}
              onNightlyRateChange={setNightlyRate}
              onPromotionCodeChange={setPromotionCode}
              onVoucherCodeChange={setVoucherCode}
              onDepositRequiredChange={setDepositRequired}
              onNoteChange={setNote}
              onBack={() => setStep(2)}
              onSubmit={() => submit(Boolean(reviewedPrice))}
            />
          ) : null}
          </View>
        </ScrollView>
        {step === 3 && selectedApartment ? (
          <ConfirmationFooter
            reviewedPrice={reviewedPrice}
            offerMode={offerMode}
            offerActionLabel={offerId ? t("reservationSales.offers.saveAsOption") : t("reservationSales.offers.saveAsOffer")}
            isSubmitting={createReservation.isPending || quoteReservation.isPending || createOffer.isPending || addOfferOption.isPending}
            onBack={() => setStep(2)}
            onSubmit={() => submit(Boolean(reviewedPrice))}
            onSaveOffer={saveOffer}
            error={formError}
          />
        ) : null}
        </BookingFieldErrorsProvider>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

function StepIndicator({ currentStep }: { currentStep: FormStep }) {
  const { Colors } = useTheme();
  const { t } = useTranslation();
  return <View style={styles.steps}>{([1, 2, 3] as FormStep[]).map((step) => <View key={step} style={styles.stepItem}><View style={[styles.stepCircle, { backgroundColor: step <= currentStep ? Colors.primary : Colors.divider }]}><Text style={[styles.stepNumber, { color: step <= currentStep ? Colors.textLight : Colors.textSecondary }]}>{step}</Text></View><Text style={[styles.stepLabel, { color: Colors.textSecondary }]}>{t(`reservationWorkflow.create.steps.${step}`)}</Text></View>)}</View>;
}

function StayStep({
  checkInDate, checkOutDate, adultCountText, childCountText, apartmentTypeId, dateField, today, onDateFieldChange, onDateSelect, onCheckInChange, onCheckOutChange, onAdultCountChange, onChildCountChange, onTypeChange, apartmentTypes, typesLoading, onContinue,
}: {
  checkInDate: string; checkOutDate: string; adultCountText: string; childCountText: string; apartmentTypeId?: number; dateField: DateField; today: string;
  onDateFieldChange: (value: DateField) => void; onDateSelect: (value: string) => void; onCheckInChange: (value: string) => void; onCheckOutChange: (value: string) => void; onAdultCountChange: (value: string) => void; onChildCountChange: (value: string) => void; onTypeChange: (value?: number) => void;
  apartmentTypes: { apartmentTypeId: number; name: string }[]; typesLoading: boolean; onContinue: () => void;
}) {
  const { Colors } = useTheme();
  const { t, i18n } = useTranslation();
  return <View style={styles.stepContent}>
    <Text style={[styles.sectionTitle, { color: Colors.textPrimary }]}>{t("reservationWorkflow.create.stayTitle")}</Text>
    <View style={styles.dateButtons}>
      <DateButton label={t("reservationWorkflow.create.checkIn")} value={checkInDate ? formatDateKey(checkInDate, i18n.language) : t("reservationWorkflow.create.chooseDate")} selected={dateField === "checkIn"} onPress={() => onDateFieldChange("checkIn")} />
      <DateButton label={t("reservationWorkflow.create.checkOut")} value={checkOutDate ? formatDateKey(checkOutDate, i18n.language) : t("reservationWorkflow.create.chooseDate")} selected={dateField === "checkOut"} onPress={() => onDateFieldChange("checkOut")} />
    </View>
    <Calendar
      minDate={today}
      markedDates={{
        ...(checkInDate ? { [checkInDate]: { selected: true, selectedColor: Colors.primary } } : {}),
        ...(checkOutDate ? { [checkOutDate]: { selected: true, selectedColor: Colors.accent } } : {}),
      }}
      onDayPress={(day) => onDateSelect(day.dateString)}
      theme={{ calendarBackground: Colors.background, dayTextColor: Colors.textPrimary, monthTextColor: Colors.textPrimary, arrowColor: Colors.primary, todayTextColor: Colors.primary }}
    />
    <View style={styles.guestInputs}>
      <View style={styles.guestInput}><Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.adults")}</Text><TextInput value={adultCountText} onChangeText={onAdultCountChange} keyboardType="number-pad" accessibilityLabel={t("reservationWorkflow.create.adultCountLabel")} style={[styles.input, { color: Colors.textPrimary, borderColor: Colors.divider, backgroundColor: Colors.background }]} /></View>
      <View style={styles.guestInput}><Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.children")}</Text><TextInput value={childCountText} onChangeText={onChildCountChange} keyboardType="number-pad" accessibilityLabel={t("reservationWorkflow.create.childCountLabel")} style={[styles.input, { color: Colors.textPrimary, borderColor: Colors.divider, backgroundColor: Colors.background }]} /></View>
    </View>
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.type")}</Text>
    {typesLoading ? <ActivityIndicator color={Colors.primary} /> : <ScrollView horizontal showsHorizontalScrollIndicator={false} contentContainerStyle={styles.chips}><FilterChip label={t("reservationWorkflow.create.allTypes")} selected={!apartmentTypeId} onPress={() => onTypeChange(undefined)} />{apartmentTypes.map((type) => <FilterChip key={type.apartmentTypeId} label={type.name} selected={apartmentTypeId === type.apartmentTypeId} onPress={() => onTypeChange(type.apartmentTypeId)} />)}</ScrollView>}
    <PrimaryButton label={t("reservationWorkflow.create.searchAvailability")} onPress={onContinue} icon="ChevronRight" />
  </View>;
}

function AvailabilityStep({ apartments, selectedApartmentId, isLoading, isError, hasNextPage, isLoadingMore, onRetry, onLoadMore, onSelect, onBack, onContinue, onJoinWaitlist }: {
  apartments: AvailableApartment[]; selectedApartmentId?: number; isLoading: boolean; isError: boolean; hasNextPage: boolean; isLoadingMore: boolean; onRetry: () => void; onLoadMore: () => void; onSelect: (value: AvailableApartment) => void; onBack: () => void; onContinue: () => void;
  onJoinWaitlist?: () => void;
}) {
  const { Colors } = useTheme();
  const { t } = useTranslation();
  return <View style={styles.stepContent}>
    <Text style={[styles.sectionTitle, { color: Colors.textPrimary }]}>{t("reservationWorkflow.create.availabilityTitle")}</Text>
    {isLoading ? <View style={styles.centered}><ActivityIndicator size="large" color={Colors.primary} /><Text style={{ color: Colors.textSecondary }}>{t("reservationWorkflow.create.loadingAvailability")}</Text></View> : isError ? <EmptyOrErrorState icon="CircleAlert" title={t("reservationWorkflow.errors.availabilityTitle")} description={t("reservationWorkflow.errors.availabilityDescription")} retryLabel={t("reservationWorkflow.common.retry")} onRetry={onRetry} /> : apartments.length === 0 ? <EmptyOrErrorState icon="SearchX" title={t("reservationWorkflow.create.emptyAvailabilityTitle")} description={t("reservationWorkflow.create.emptyAvailabilityDescription")} /> : <View style={styles.availableList}>{apartments.map((apartment) => <AvailableApartmentCard key={apartment.apartmentId} apartment={apartment} selected={apartment.apartmentId === selectedApartmentId} onPress={() => onSelect(apartment)} />)}{hasNextPage ? <Pressable accessibilityRole="button" onPress={onLoadMore} disabled={isLoadingMore}><Text style={{ color: Colors.primary, fontWeight: "700" }}>{isLoadingMore ? t("reservationWorkflow.common.loading") : t("reservationWorkflow.create.loadMore")}</Text></Pressable> : null}</View>}
    {onJoinWaitlist && !isLoading && !isError && !apartments.length ? (
      <PrimaryButton label={t("reservationWorkflow.waitlist.add")} onPress={onJoinWaitlist} icon="Plus" />
    ) : null}
    <View style={styles.actionRow}><SecondaryButton label={t("reservationWorkflow.common.back")} onPress={onBack} /><View style={styles.actionGrow}><PrimaryButton label={t("reservationWorkflow.common.continue")} onPress={onContinue} disabled={!selectedApartmentId} icon="ChevronRight" /></View></View>
  </View>;
}

function ConfirmationStep({ apartment, checkInDate, checkOutDate, adultCount, childCount, nightlyRate, ratePlans, selectedRatePlanId, onRatePlanChange, stayPackages, selectedStayPackageId, onStayPackageChange, extraServices, selectedExtraServiceIds, extraQuantities, onExtraQuantityChange, onToggleExtraService, promotionCode, voucherCode, depositRequired, depositDeadline, onDepositDeadlineChange, note, locale, isSubmitting, offerMode, onSaveOffer, offerActionLabel, contactFields, reviewedPrice, onNightlyRateChange, onPromotionCodeChange, onVoucherCodeChange, onDepositRequiredChange, onNoteChange, onBack, onSubmit, removedExtrasNotice }: {
  apartment: AvailableApartment; checkInDate: string; checkOutDate: string; adultCount: number; childCount: number; nightlyRate: string;
  ratePlans: RatePlan[]; selectedRatePlanId?: number; onRatePlanChange: (value: number) => void;
  stayPackages: StayPackage[]; selectedStayPackageId?: number; onStayPackageChange: (value?: number) => void;
  extraServices: ExtraService[]; selectedExtraServiceIds: number[]; onToggleExtraService: (value: number) => void;
  extraQuantities: Record<number, string>; onExtraQuantityChange: (id: number, quantity: string) => void;
  depositDeadline?: Date; onDepositDeadlineChange: (date?: Date) => void;
  promotionCode: string; voucherCode: string; depositRequired: string; note: string; locale: string; isSubmitting: boolean;
  offerMode: boolean; onSaveOffer: () => void; offerActionLabel: string;
  contactFields: React.ReactNode; reviewedPrice?: ReservationPricing;
  onNightlyRateChange: (value: string) => void; onPromotionCodeChange: (value: string) => void; onVoucherCodeChange: (value: string) => void; onDepositRequiredChange: (value: string) => void; onNoteChange: (value: string) => void; onBack: () => void; onSubmit: () => void;
  removedExtrasNotice?: string;
}) {
  const { Colors } = useTheme();
  const { t } = useTranslation();
  const [choosingDeadline, setChoosingDeadline] = useState(false);
  return <View style={styles.stepContent}>
    <Text style={[styles.sectionTitle, { color: Colors.textPrimary }]}>{t("reservationWorkflow.create.confirmTitle")}</Text>
    <View style={[styles.summaryCard, { borderColor: Colors.divider, backgroundColor: Colors.background }]}>
      <Text style={[styles.summaryApartment, { color: Colors.textPrimary }]}>{apartment.name}</Text>
      <Text style={{ color: Colors.textSecondary }}>{apartment.address}</Text>
      <Text style={{ color: Colors.textSecondary }}>{formatDateKey(checkInDate, locale)} — {formatDateKey(checkOutDate, locale)}</Text>
      <Text style={{ color: Colors.textSecondary }}>{getNights(checkInDate, checkOutDate)} {t("reservationWorkflow.common.nights")} · {t("reservationWorkflow.create.guestSummary", { adults: adultCount, children: childCount })}</Text>
      <Text style={{ color: Colors.textSecondary }}>{t("reservationWorkflow.create.defaultNightlyRate")}: {" "}{formatMoney(apartment.defaultNightlyRate, t("reservationWorkflow.common.currency"))}</Text>
    </View>
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.ratePlan")}</Text>
    <View accessibilityRole="radiogroup" style={styles.optionList}>
      {ratePlans.map((ratePlan) => <OptionCard key={ratePlan.ratePlanId} kind="radio"
        title={ratePlan.name}
        price={Number(ratePlan.boardSupplementPerNight) > 0
          ? t("reservationWorkflow.create.supplement", { amount: formatMoney(ratePlan.boardSupplementPerNight, t("reservationWorkflow.common.currency")) })
          : t("reservationWorkflow.create.noSupplement")}
        selected={selectedRatePlanId === ratePlan.ratePlanId} onPress={() => onRatePlanChange(ratePlan.ratePlanId)} />)}
    </View>
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.stayPackage")}</Text>
    <View accessibilityRole="radiogroup" style={styles.optionList}>
      <OptionCard kind="radio" title={t("reservationWorkflow.create.noStayPackage")}
        selected={!selectedStayPackageId} onPress={() => onStayPackageChange(undefined)} />
      {stayPackages.map((stayPackage) => <OptionCard key={stayPackage.stayPackageId} kind="radio"
        title={stayPackage.name} description={stayPackage.description ?? undefined}
        price={t("reservationWorkflow.create.packagePrice", { amount: formatMoney(stayPackage.price, t("reservationWorkflow.common.currency")) })}
        selected={selectedStayPackageId === stayPackage.stayPackageId} onPress={() => onStayPackageChange(stayPackage.stayPackageId)} />)}
    </View>
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.extraServices")}</Text>
    {removedExtrasNotice ? <View accessibilityRole="alert" accessibilityLiveRegion="polite"
      style={[styles.footerError, { borderColor: Colors.error }]}>
      <Icon name="TriangleAlert" size={18} color={Colors.error} />
      <Text style={{ color: Colors.textPrimary, flex: 1, fontWeight: "600" }}>{removedExtrasNotice}</Text>
    </View> : null}
    <View style={styles.optionList}>
      {extraServices.map((extraService) => {
        const unit = t(extraService.pricingUnit === "PER_NIGHT" ? "reservationWorkflow.booking.perNight" : "reservationWorkflow.booking.perStay");
        return <OptionCard key={extraService.extraServiceId} kind="checkbox"
          title={extraService.name} description={extraService.description ?? undefined}
          price={`${formatMoney(extraService.price, t("reservationWorkflow.common.currency"))} ${unit}`}
          selected={selectedExtraServiceIds.includes(extraService.extraServiceId)}
          onPress={() => onToggleExtraService(extraService.extraServiceId)} />;
      })}
    </View>
    {extraServices.filter(({ extraServiceId }) => selectedExtraServiceIds.includes(extraServiceId)).map((service) => {
      const label = t("reservationWorkflow.booking.extraQuantity", { name: service.name });
      return <View key={service.extraServiceId}>
        <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{label}</Text>
        <BookingInput field={quantityField(service.extraServiceId)} value={extraQuantities[service.extraServiceId] ?? "1"}
          onChangeText={(value) => onExtraQuantityChange(service.extraServiceId, value.replace(/[^0-9]/g, ""))}
          accessibilityLabel={label} keyboardType="number-pad" maxLength={3} />
      </View>;
    })}
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.overrideRate")}</Text>
    <BookingInput field="nightlyRate" value={nightlyRate} onChangeText={onNightlyRateChange} keyboardType="decimal-pad" placeholder={t("reservationWorkflow.create.overridePlaceholder")} accessibilityLabel={t("reservationWorkflow.create.overrideRate")} />
    <Text style={[styles.helper, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.overrideHint")}</Text>
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.promotionCode")}</Text>
    <BookingInput field="promotionCode" value={promotionCode} onChangeText={onPromotionCodeChange} autoCapitalize="characters" maxLength={40} placeholder={t("reservationWorkflow.create.promotionPlaceholder")} accessibilityLabel={t("reservationWorkflow.create.promotionCode")} />
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.voucher")}</Text>
    <BookingInput field="voucherCode" value={voucherCode} onChangeText={onVoucherCodeChange} autoCapitalize="characters" maxLength={40} placeholder={t("reservationWorkflow.create.voucherPlaceholder")} accessibilityLabel={t("reservationWorkflow.create.voucher")} />
    <Text style={[styles.helper, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.voucherHint")}</Text>
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.deposit")}</Text>
    <BookingInput field="deposit" value={depositRequired} onChangeText={onDepositRequiredChange} keyboardType="decimal-pad" placeholder="0.00" accessibilityLabel={t("reservationWorkflow.create.deposit")} />
    <Text style={[styles.helper, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.depositHint")}</Text>
    {Number(normalizeDecimalInput(depositRequired)) > 0 ? <View style={styles.stepContent}>
      <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.booking.setDepositDeadline")}</Text>
      <View style={styles.actionRow}>
        <SecondaryButton label={depositDeadline?.toLocaleString(locale, { dateStyle: "short", timeStyle: "short" })
          ?? t("reservationWorkflow.booking.defaultDepositDeadline")} onPress={() => setChoosingDeadline(true)} />
        {depositDeadline ? <SecondaryButton label={t("reservationWorkflow.filters.reset")}
          onPress={() => onDepositDeadlineChange()} /> : null}
      </View>
      <DateTimePicker visible={choosingDeadline} initialValue={depositDeadline ?? null}
        onClose={() => setChoosingDeadline(false)} minimumDate={new Date()}
        onConfirm={(date) => { onDepositDeadlineChange(date); setChoosingDeadline(false); }} />
    </View> : null}
    <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.note")}</Text>
    <BookingInput field="note" value={note} onChangeText={onNoteChange} maxLength={256} multiline accessibilityLabel={t("reservationWorkflow.create.note")} extraStyle={styles.noteInput} />
    <Text style={[styles.helper, { color: Colors.textSecondary }]}>{note.length}/256</Text>
    {contactFields}
    {reviewedPrice && (
      <View style={[styles.summaryCard, { borderColor: Colors.primary, backgroundColor: Colors.background }]}>
        <Text style={[styles.sectionTitle, { color: Colors.textPrimary }]}>{t("reservationWorkflow.booking.reviewTitle")}</Text>
        <ReservationPriceBreakdown pricing={reviewedPrice} />
      </View>
    )}
    {reviewedPrice ? <Pressable accessibilityRole="button" onPress={offerMode ? onSubmit : onSaveOffer} disabled={isSubmitting}
      accessibilityLabel={offerMode ? t("reservationSales.offers.bookInstead") : t("reservationSales.offers.saveAsOffer")}>
      <Text style={{ color: Colors.primary, fontWeight: "700", textAlign: "center" }}>
        {offerMode ? t("reservationSales.offers.bookInstead") : t("reservationSales.offers.saveAsOffer")}
      </Text>
    </Pressable> : null}
  </View>;
}

/** Total and the main actions stay at the bottom of the screen on the confirmation step. */
function ConfirmationFooter({ reviewedPrice, offerMode, offerActionLabel, isSubmitting, onBack, onSubmit, onSaveOffer, error }: {
  reviewedPrice?: ReservationPricing; offerMode: boolean; offerActionLabel: string; isSubmitting: boolean;
  onBack: () => void; onSubmit: () => void; onSaveOffer: () => void; error?: string;
}) {
  const { Colors } = useTheme();
  const { t } = useTranslation();
  return <View style={[styles.footer, { borderColor: Colors.divider, backgroundColor: Colors.background }]}>
    {error ? <View accessibilityRole="alert" accessibilityLiveRegion="polite" style={[styles.footerError, { borderColor: Colors.error }]}>
      <Icon name="CircleAlert" size={18} color={Colors.error} />
      <Text style={{ color: Colors.error, flex: 1, fontWeight: "600" }}>{error}</Text>
    </View> : null}
    <View style={styles.footerTotal}>
      <Text style={[styles.fieldLabel, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.total")}</Text>
      {reviewedPrice
        ? <Text accessibilityLiveRegion="polite" style={[styles.footerAmount, { color: Colors.textPrimary }]}>{formatMoney(reviewedPrice.totalDue, t("reservationWorkflow.common.currency"))}</Text>
        : <Text style={[styles.helper, styles.footerPending, { color: Colors.textSecondary }]}>{t("reservationWorkflow.create.totalPending")}</Text>}
    </View>
    <View style={styles.actionRow}>
      <SecondaryButton label={t("reservationWorkflow.common.back")} onPress={onBack} />
      <View style={styles.actionGrow}>
        {offerMode && reviewedPrice
          ? <PrimaryButton label={offerActionLabel} onPress={onSaveOffer} loading={isSubmitting} icon="Save" />
          : <PrimaryButton label={reviewedPrice ? t("reservationWorkflow.create.create") : t("reservationWorkflow.booking.review")}
            onPress={onSubmit} loading={isSubmitting} icon={reviewedPrice ? "Save" : "ClipboardCheck"} />}
      </View>
    </View>
  </View>;
}

function OptionCard({ kind, title, description, price, selected, onPress }: {
  kind: "radio" | "checkbox"; title: string; description?: string; price?: string; selected: boolean; onPress: () => void;
}) {
  const { Colors } = useTheme();
  const icon = kind === "radio" ? (selected ? "CircleCheck" : "Circle") : (selected ? "SquareCheck" : "Square");
  return <Pressable accessibilityRole={kind} accessibilityState={kind === "radio" ? { selected } : { checked: selected }}
    accessibilityLabel={price ? `${title}, ${price}` : title} onPress={onPress}
    style={[styles.optionCard, { borderColor: selected ? Colors.primary : Colors.divider, backgroundColor: Colors.background }]}>
    <Icon name={icon} size={22} color={selected ? Colors.primary : Colors.tertiary} />
    <View style={styles.optionCopy}>
      <Text style={[styles.optionTitle, { color: Colors.textPrimary }]}>{title}</Text>
      {description ? <Text style={[styles.helper, { color: Colors.textSecondary }]}>{description}</Text> : null}
    </View>
    {price ? <Text style={[styles.optionPrice, { color: Colors.textPrimary }]}>{price}</Text> : null}
  </Pressable>;
}

function DateButton({ label, value, selected, onPress }: { label: string; value: string; selected: boolean; onPress: () => void }) {
  const { Colors } = useTheme();
  return <Pressable accessibilityRole="button" accessibilityLabel={label} onPress={onPress} style={[styles.dateButton, { borderColor: selected ? Colors.primary : Colors.divider, backgroundColor: Colors.background }]}><Text style={{ color: Colors.textSecondary, fontSize: 12, fontWeight: "700" }}>{label}</Text><Text style={{ color: Colors.textPrimary, fontWeight: "700" }} numberOfLines={1}>{value}</Text></Pressable>;
}

function AvailableApartmentCard({ apartment, selected, onPress }: { apartment: AvailableApartment; selected: boolean; onPress: () => void }) {
  const { Colors } = useTheme();
  const { t } = useTranslation();
  return <Pressable accessibilityRole="radio" accessibilityState={{ selected }} accessibilityLabel={apartment.name} onPress={onPress} style={[styles.availableCard, { borderColor: selected ? Colors.primary : Colors.divider, backgroundColor: Colors.background }]}><View style={styles.availableCopy}><Text style={[styles.summaryApartment, { color: Colors.textPrimary }]}>{apartment.name}</Text><Text style={{ color: Colors.textSecondary }}>{apartment.apartmentTypeName} · {apartment.capacity} {t("reservationWorkflow.common.guests")}</Text><Text style={{ color: Colors.textSecondary }}>{formatMoney(apartment.defaultNightlyRate, t("reservationWorkflow.common.currency"))}</Text></View><Icon name={selected ? "CircleCheck" : "Circle"} size={24} color={selected ? Colors.primary : Colors.tertiary} /></Pressable>;
}

function SecondaryButton({ label, onPress }: { label: string; onPress: () => void }) {
  const { Colors } = useTheme();
  return <Pressable accessibilityRole="button" accessibilityLabel={label} onPress={onPress} style={[styles.secondaryButton, { borderColor: Colors.divider }]}><Text style={{ color: Colors.textPrimary, fontWeight: "700" }}>{label}</Text></Pressable>;
}

const styles = StyleSheet.create({
  screen: { flex: 1 }, content: { padding: 16, paddingBottom: 32, gap: 12 }, title: { fontSize: 24, fontWeight: "700" }, subtitle: { fontSize: 14, lineHeight: 20 }, steps: { flexDirection: "row", justifyContent: "space-between", gap: 8, marginVertical: 4 }, stepItem: { flex: 1, alignItems: "center", gap: 4 }, stepCircle: { width: 28, height: 28, borderRadius: 14, alignItems: "center", justifyContent: "center" }, stepNumber: { fontSize: 13, fontWeight: "700" }, stepLabel: { fontSize: 11, fontWeight: "600", textAlign: "center" }, errorBox: { borderWidth: 1, borderRadius: 12, padding: 11, flexDirection: "row", gap: 8, alignItems: "center" }, stepContent: { gap: 10 }, sectionTitle: { fontSize: 18, fontWeight: "700" }, dateButtons: { flexDirection: "row", gap: 8 }, dateButton: { flex: 1, minHeight: 62, borderWidth: 1, borderRadius: 12, padding: 10, gap: 4 }, fieldLabel: { fontSize: 13, fontWeight: "700", marginTop: 2 }, guestInputs: { flexDirection: "row", gap: 10 }, guestInput: { flex: 1, gap: 4 }, input: { minHeight: 46, borderWidth: 1, borderRadius: 12, paddingHorizontal: 12, fontSize: 15 }, noteInput: { minHeight: 94, textAlignVertical: "top", paddingTop: 11 }, chips: { gap: 8, paddingRight: 4 }, centered: { minHeight: 160, alignItems: "center", justifyContent: "center", gap: 12 }, availableList: { gap: 9 }, availableCard: { borderWidth: 1, borderRadius: 14, padding: 13, flexDirection: "row", alignItems: "center", gap: 12 }, availableCopy: { flex: 1, gap: 3 }, summaryCard: { borderWidth: 1, borderRadius: 14, padding: 14, gap: 5 }, summaryApartment: { fontSize: 16, fontWeight: "700" }, helper: { fontSize: 12, lineHeight: 17 }, actionRow: { flexDirection: "row", alignItems: "center", gap: 10, marginTop: 5 }, actionGrow: { flex: 1 }, optionList: { gap: 8 }, optionCard: { borderWidth: 1, borderRadius: 12, padding: 12, flexDirection: "row", alignItems: "flex-start", gap: 10, minHeight: 52 }, optionCopy: { flex: 1, gap: 3 }, optionTitle: { fontSize: 15, fontWeight: "700" }, optionPrice: { fontSize: 14, fontWeight: "700", textAlign: "right", maxWidth: "42%" }, contentInner: { gap: 12 }, footerError: { flexDirection: "row", alignItems: "center", gap: 8, borderWidth: 1, borderRadius: 10, padding: 9 }, footer: { borderTopWidth: 1, paddingHorizontal: 16, paddingTop: 10, paddingBottom: 12, gap: 8 }, footerTotal: { flexDirection: "row", alignItems: "baseline", justifyContent: "space-between", gap: 10 }, footerAmount: { fontSize: 20, fontWeight: "800" }, footerPending: { flex: 1, textAlign: "right" }, secondaryButton: { minHeight: 46, borderWidth: 1, borderRadius: 12, paddingHorizontal: 16, alignItems: "center", justifyContent: "center" },
});
