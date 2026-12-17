import { reservationOfferService, reservationSalesQueryKeys } from "@/src/api/services/reservationSalesService";
import { reservationWorkflowQueryKeys } from "@/src/api/services/reservationWorkflowService";
import DateTimePicker from "@/src/components/organisms/DateTimePicker/DateTimePicker";
import { InvalidRouteState } from "@/src/components/screens/InvalidRouteState";
import { PrimaryButton } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import { formatDateKey, formatMoney } from "@/src/components/screens/ReservationWorkflowScreen/reservationWorkflowHelpers";
import { ReservationPriceBreakdown } from "@/src/components/screens/ReservationWorkflowScreen/ReservationPriceBreakdown";
import { useTheme } from "@/src/providers/ThemeProvider";
import { ReservationOffer } from "@/src/types/types";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { parsePositiveId } from "@/src/util/idParams";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { isAxiosError } from "axios";
import { router, useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, RefreshControl, ScrollView, Text, View } from "react-native";
import { GuestEmailResult, OutlineButton, SalesField, SalesMessage, SalesRow, SalesSection, salesStyles } from "./SalesUi";

export default function ReservationOfferDetailScreen() {
  const params = useLocalSearchParams<{ offerId?: string }>();
  const offerId = parsePositiveId(params.offerId);
  const { t, i18n } = useTranslation();
  const { Colors } = useTheme();
  const client = useQueryClient();
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [expandedOption, setExpandedOption] = useState<number>();
  const [choosingValidity, setChoosingValidity] = useState(false);
  const [declining, setDeclining] = useState(false);
  const [declineReason, setDeclineReason] = useState("");
  const offer = useQuery({
    queryKey: reservationSalesQueryKeys.offer(offerId ?? 0),
    queryFn: () => reservationOfferService.find(offerId!),
    enabled: offerId !== null,
  });
  const emails = useQuery({
    queryKey: reservationSalesQueryKeys.offerEmails(offerId ?? 0),
    queryFn: () => reservationOfferService.emails(offerId!),
    enabled: offerId !== null,
  });
  const update = (next: ReservationOffer) => {
    client.setQueryData(reservationSalesQueryKeys.offer(next.offerId), next);
    void client.invalidateQueries({ queryKey: reservationSalesQueryKeys.offers });
  };
  const failure = (cause: unknown) => {
    setMessage("");
    const code = isAxiosError(cause) ? cause.response?.data?.code : undefined;
    if (code === "RESERVATION_PRICE_CHANGED") {
      setError(t("reservationSales.offers.priceChanged"));
    } else if (code === "RESERVATION_UNAVAILABLE") {
      setError(t("reservationSales.offers.roomTaken"));
    } else {
      setError(getUserFacingErrorMessage(cause, t("reservationSales.offers.actionError")));
    }
  };
  const send = useMutation({
    mutationFn: reservationOfferService.send,
    onSuccess: (next) => {
      update(next);
      void emails.refetch();
      setError("");
      setMessage(next.lastEmail?.status === "FAILED" ? "" : t(`reservationSales.email.result.${next.lastEmail?.status ?? "SENT"}`));
      if (next.lastEmail?.status === "FAILED") setError(t("reservationSales.email.result.FAILED"));
    },
    onError: failure,
  });
  const accept = useMutation({
    mutationFn: reservationOfferService.accept,
    onSuccess: (next) => {
      update(next);
      void client.invalidateQueries({ queryKey: reservationWorkflowQueryKeys.root });
      if (next.reservationId) {
        router.replace({ pathname: "/(home)/reservations/[id]", params: { id: String(next.reservationId) } });
      }
    },
    onError: failure,
  });
  const removeOption = useMutation({ mutationFn: reservationOfferService.removeOption, onSuccess: update, onError: failure });
  const validity = useMutation({
    mutationFn: reservationOfferService.updateValidity,
    onSuccess: (next) => { update(next); setError(""); setMessage(t("reservationSales.offers.validityUpdated")); },
    onError: failure,
  });
  const decline = useMutation({
    mutationFn: reservationOfferService.decline,
    onSuccess: (next) => { update(next); setDeclining(false); setDeclineReason(""); },
    onError: failure,
  });

  if (offerId === null) {
    return <InvalidRouteState fallbackHref="/(home)/reservations/offers" />;
  }
  if (offer.isPending) {
    return <View style={[salesStyles.screen, { justifyContent: "center", backgroundColor: Colors.screenBackground }]}><ActivityIndicator color={Colors.primary} /></View>;
  }
  if (offer.isError || !offer.data) {
    return <View style={[salesStyles.content, { backgroundColor: Colors.screenBackground }]}>
      <SalesMessage tone="error" text={t("reservationSales.offers.loadError")} />
      <PrimaryButton label={t("reservationWorkflow.common.retry")} icon="RefreshCw" onPress={() => void offer.refetch()} />
    </View>;
  }
  const data = offer.data;
  const open = (data.status === "DRAFT" || data.status === "SENT") && !data.lapsed;
  const allArrivalsPassed = data.options.every((option) => option.arrivalPassed);
  // A new validity date only helps while at least one option can still start.
  const canReopen = !allArrivalsPassed
    && (data.status === "EXPIRED" || (data.lapsed && data.status !== "ACCEPTED" && data.status !== "DECLINED"));
  const closeReasonKeys: Record<string, string> = {
    "Offer validity date passed.": "reservationSales.offers.closeReasons.validity",
    "The arrival dates of all options have passed.": "reservationSales.offers.closeReasons.arrival",
  };
  const currency = t("reservationWorkflow.common.currency");
  const first = data.options[0];
  const latestValidity = first ? new Date(`${first.checkInDate}T23:59:00`) : undefined;

  return <ScrollView style={{ backgroundColor: Colors.screenBackground }} contentContainerStyle={salesStyles.content}
    keyboardShouldPersistTaps="handled"
    refreshControl={<RefreshControl refreshing={offer.isRefetching} onRefresh={() => { void offer.refetch(); void emails.refetch(); }} tintColor={Colors.primary} />}>
    <Text style={[salesStyles.title, { color: Colors.textPrimary }]}>{data.guestName}</Text>
    <Text style={{ color: Colors.textSecondary }}>
      {data.offerCode} · {t(`reservationSales.offers.status.${data.status}`)}
      {data.lapsed ? ` · ${t("reservationSales.offers.lapsed")}` : ""}
    </Text>
    {error ? <SalesMessage tone="error" text={error} /> : null}
    {message ? <SalesMessage tone="success" text={message} /> : null}
    <SalesSection title={t("reservationSales.offers.details")}>
      <SalesRow label={t("reservationSales.offers.validUntilLabel")} value={new Date(data.validUntil).toLocaleString(i18n.language)} />
      {data.guestEmail ? <SalesRow label={t("reservationWorkflow.booking.email")} value={data.guestEmail} /> : null}
      {data.guestPhone ? <SalesRow label={t("reservationWorkflow.booking.phone")} value={data.guestPhone} /> : null}
      <SalesRow label={t("reservationWorkflow.booking.source")} value={t(`reservationWorkflow.booking.sources.${data.bookingSource}`)} />
      {data.note ? <Text style={{ color: Colors.textSecondary }}>{data.note}</Text> : null}
      {data.closeReason ? <Text style={{ color: Colors.textSecondary }}>
        {closeReasonKeys[data.closeReason] ? t(closeReasonKeys[data.closeReason]) : data.closeReason}
      </Text> : null}
      {allArrivalsPassed && data.status !== "ACCEPTED" ? <SalesMessage tone="error" text={t("reservationSales.offers.allArrivalsPassed")} /> : null}
      <Text style={{ color: Colors.textSecondary, fontSize: 13 }}>{t("reservationSales.offers.noHoldHint")}</Text>
    </SalesSection>
    {data.reservationId ? <SalesSection title={t("reservationSales.offers.accepted")}>
      <SalesRow label={t("reservationSales.offers.confirmation")} value={data.confirmationCode ?? "—"} strong />
      <PrimaryButton label={t("reservationWorkflow.waitlist.openBooking")} icon="ChevronRight"
        onPress={() => router.push({ pathname: "/(home)/reservations/[id]", params: { id: String(data.reservationId) } })} />
    </SalesSection> : null}
    {data.options.map((option) => <SalesSection key={option.optionId}
      title={t("reservationSales.offers.optionTitle", { number: option.optionNumber }) + (option.label ? ` · ${option.label}` : "")}>
      <SalesRow label={t("reservationSales.offers.room")} value={`${option.apartmentName} · ${option.apartmentTypeName}`} />
      <SalesRow label={t("reservationWorkflow.detail.stay")}
        value={`${formatDateKey(option.checkInDate, i18n.language)} – ${formatDateKey(option.checkOutDate, i18n.language)}`} />
      <SalesRow label={t("reservationWorkflow.detail.guests")}
        value={t("reservationWorkflow.create.guestSummary", { adults: option.adultCount, children: option.childCount })} />
      <SalesRow label={t("reservationWorkflow.create.ratePlan")} value={option.pricing.ratePlanName} />
      <SalesRow label={t("reservationWorkflow.detail.total")} value={formatMoney(option.quotedTotal, currency)} strong />
      {option.quotedDeposit > 0 ? <SalesRow label={t("reservationWorkflow.create.deposit")} value={formatMoney(option.quotedDeposit, currency)} /> : null}
      {option.arrivalPassed && data.acceptedOptionId !== option.optionId
        ? <Text style={{ color: Colors.error, fontWeight: "700" }}>{t("reservationSales.offers.arrivalPassed")}</Text> : null}
      {data.acceptedOptionId === option.optionId ? <Text style={{ color: Colors.success, fontWeight: "700" }}>{t("reservationSales.offers.acceptedOption")}</Text> : null}
      <OutlineButton label={expandedOption === option.optionId ? t("reservationSales.offers.hidePrice") : t("reservationSales.offers.showPrice")}
        onPress={() => setExpandedOption(expandedOption === option.optionId ? undefined : option.optionId)} />
      {expandedOption === option.optionId ? <ReservationPriceBreakdown pricing={option.pricing} /> : null}
      {open ? <View style={salesStyles.wrap}>
        <PrimaryButton label={t("reservationSales.offers.accept")} icon="ClipboardCheck" loading={accept.isPending}
          disabled={option.arrivalPassed}
          onPress={() => { setError(""); accept.mutate({ offerId, optionId: option.optionId }); }} />
        {data.options.length > 1 ? <OutlineButton danger label={t("reservationSales.offers.removeOption")}
          onPress={() => removeOption.mutate({ offerId, optionId: option.optionId })} /> : null}
      </View> : null}
    </SalesSection>)}
    {open ? <SalesSection title={t("reservationSales.offers.actions")}>
      <PrimaryButton label={t("reservationSales.offers.send")} icon="ChevronRight" loading={send.isPending}
        disabled={!data.guestEmail} onPress={() => { setError(""); send.mutate(offerId); }} />
      {!data.guestEmail ? <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.offers.noEmail")}</Text> : null}
      {first ? <PrimaryButton label={t("reservationSales.offers.addOption")} icon="Plus" onPress={() => router.push({
        pathname: "/(home)/reservations/addReservation",
        params: {
          offerId: String(offerId), arrival: first.checkInDate, departure: first.checkOutDate,
          adults: String(first.adultCount), children: String(first.childCount),
        },
      })} /> : null}
    </SalesSection> : null}
    {open || canReopen ? <SalesSection title={t("reservationSales.offers.validityTitle")}>
      <OutlineButton label={t("reservationSales.offers.changeValidity")} onPress={() => setChoosingValidity(true)} />
      <DateTimePicker visible={choosingValidity} initialValue={new Date(data.validUntil)} minimumDate={new Date()}
        maximumDate={latestValidity} onClose={() => setChoosingValidity(false)}
        onConfirm={(date) => { setChoosingValidity(false); validity.mutate({ offerId, validUntil: date.toISOString() }); }} />
      {!declining ? <OutlineButton danger label={t("reservationSales.offers.decline")} onPress={() => setDeclining(true)} /> : <>
        <SalesField label={t("reservationSales.offers.declineReason")} value={declineReason} onChangeText={setDeclineReason} maxLength={300} multiline />
        <View style={salesStyles.wrap}>
          <OutlineButton label={t("reservationWorkflow.common.back")} onPress={() => setDeclining(false)} />
          <OutlineButton danger label={t("reservationSales.offers.confirmDecline")} disabled={!declineReason.trim()}
            onPress={() => decline.mutate({ offerId, reason: declineReason.trim() })} />
        </View>
      </>}
    </SalesSection> : null}
    <SalesSection title={t("reservationSales.email.history")}>
      {emails.data?.length === 0 ? <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.email.none")}</Text> : null}
      {emails.data?.map((email) => <GuestEmailResult key={email.emailId} email={email} />)}
    </SalesSection>
  </ScrollView>;
}
