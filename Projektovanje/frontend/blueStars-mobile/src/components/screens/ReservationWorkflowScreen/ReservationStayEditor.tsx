import { DateField } from "@/src/components/molecules/DateField/DateField";
import { useReservationAvailability, useUpdateReservationStay } from "@/src/hooks/useReservationWorkflows";
import { useTheme } from "@/src/providers/ThemeProvider";
import { ReservationDetails, ReservationPricing } from "@/src/types/types";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { parseDateKeyToLocalNoon } from "@/src/util/dateKey";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { FilterChip, PrimaryButton } from "./ReservationWorkflowUi";
import { addCalendarDays, formatMoney, getLocalDateKey, getNights, isStayPeriodValid } from "./reservationWorkflowHelpers";

export function ReservationStayEditor({ reservation, pricing, onSaved }: {
  reservation: ReservationDetails;
  pricing?: ReservationPricing;
  onSaved: () => void;
}) {
  const { Colors } = useTheme();
  const { t } = useTranslation();
  const inHouse = reservation.status === "CHECKED_IN";
  const today = getLocalDateKey();
  const [arrival, setArrival] = useState(reservation.checkInDate);
  const [departure, setDeparture] = useState(reservation.checkOutDate);
  const [target, setTarget] = useState(reservation.apartmentId);
  const [reason, setReason] = useState("");
  const [error, setError] = useState("");
  const start = inHouse ? today : arrival;
  const stayValid = isStayPeriodValid(start, departure);
  const available = useReservationAvailability({
    checkInDate: start, checkOutDate: departure, guestCount: reservation.guestCount, size: 20, sort: "name,asc",
  }, stayValid);
  const update = useUpdateReservationStay();
  const rooms = available.apartments.filter((apartment) => apartment.apartmentId !== reservation.apartmentId);
  const nextDay = addCalendarDays(start, 1);
  const expectedTotal = pricing && stayValid ? estimateTotal(reservation, pricing, arrival, departure) : undefined;

  function save() {
    setError("");
    if (!stayValid || !reason.trim()) {
      setError(t("reservationWorkflow.booking.changeValidation"));
      return;
    }
    update.mutate({
      reservationId: reservation.reservationId,
      request: {
        checkInDate: arrival,
        checkOutDate: departure,
        apartmentId: target,
        expectedVersion: reservation.version,
        reason: reason.trim(),
      },
    }, {
      onSuccess: onSaved,
      onError: (failure) => setError(getUserFacingErrorMessage(failure, t("reservationWorkflow.errors.stay"))),
    });
  }

  return <View style={styles.form}>
    {!inHouse && <DateField label={t("reservationWorkflow.booking.checkInDate")} value={arrival}
      onChange={(date) => { setArrival(date); setTarget(reservation.apartmentId); }}
      minimumDate={parseDateKeyToLocalNoon(today) ?? undefined} required />}
    <DateField label={t("reservationWorkflow.booking.checkOutDate")} value={departure}
      onChange={(date) => { setDeparture(date); setTarget(reservation.apartmentId); }}
      minimumDate={parseDateKeyToLocalNoon(nextDay) ?? undefined} required />
    <Text style={{ color: Colors.textPrimary }}>{t("reservationWorkflow.booking.rooms")}</Text>
    <ScrollView horizontal contentContainerStyle={styles.choices}>
      <FilterChip label={t("reservationWorkflow.booking.currentRoom")} selected={target === reservation.apartmentId}
        onPress={() => setTarget(reservation.apartmentId)} />
      {rooms.map((apartment) => <FilterChip key={apartment.apartmentId} label={apartment.name}
        selected={target === apartment.apartmentId} onPress={() => setTarget(apartment.apartmentId)} />)}
      {available.hasNextPage && <FilterChip label={t("reservationWorkflow.create.loadMore")} selected={false}
        onPress={() => void available.fetchNextPage()} />}
    </ScrollView>
    {available.isFetching && <Text style={{ color: Colors.textSecondary }}>{t("reservationWorkflow.create.loadingAvailability")}</Text>}
    {expectedTotal !== undefined && <Text style={{ color: Colors.textPrimary }}>
      {t("reservationWorkflow.booking.estimatedTotal", {
        total: formatMoney(expectedTotal, t("reservationWorkflow.common.currency")),
      })}
    </Text>}
    <Text style={{ color: Colors.textPrimary }}>{t("reservationWorkflow.booking.moveReason")}</Text>
    <TextInput value={reason} onChangeText={setReason} maxLength={150}
      accessibilityLabel={t("reservationWorkflow.booking.moveReason")}
      style={[styles.input, { color: Colors.textPrimary, backgroundColor: Colors.background, borderColor: Colors.divider }]} />
    {error ? <Text accessibilityRole="alert" style={{ color: Colors.error }}>{error}</Text> : null}
    <PrimaryButton label={t("reservationWorkflow.detail.saveStay")} icon="Save" onPress={save} loading={update.isPending} />
  </View>;
}

function estimateTotal(reservation: ReservationDetails, pricing: ReservationPricing, arrival: string, departure: string) {
  const nights = getNights(arrival, departure);
  const cents = (amount: string | number) => Math.round(Number(amount) * 100);
  const room = cents(reservation.nightlyRate) * nights;
  const board = Math.round(cents(pricing.boardTotal) / Math.max(1, pricing.nights)) * nights;
  const extras = pricing.extraServices.reduce((sum, item) => (
    sum + cents(item.unitPrice) * item.quantity * (item.pricingUnit === "PER_NIGHT" ? nights : 1)
  ), 0);
  return Math.max(0, room + board + extras + cents(pricing.packageTotal)
    - cents(pricing.promotionDiscount) - cents(pricing.voucherAmount)) / 100;
}

const styles = StyleSheet.create({
  form: { gap: 10 },
  choices: { gap: 8 },
  input: { minHeight: 46, borderRadius: 10, borderWidth: 1, paddingHorizontal: 12 },
});
