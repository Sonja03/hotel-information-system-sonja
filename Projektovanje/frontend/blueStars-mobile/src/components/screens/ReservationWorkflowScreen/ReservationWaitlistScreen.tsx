import { reservationWaitlistService, waitlistQueryKey } from "@/src/api/services/reservationWaitlistService";
import { DateField } from "@/src/components/molecules/DateField/DateField";
import { useTheme } from "@/src/providers/ThemeProvider";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { router, useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, ScrollView, StyleSheet, Text, TextInput, View } from "react-native";
import { formatDateKey, getLocalDateKey, isStayPeriodValid } from "./reservationWorkflowHelpers";
import { FilterChip, PrimaryButton } from "./ReservationWorkflowUi";

export default function ReservationWaitlistScreen() {
  const params = useLocalSearchParams<{ arrival?: string; departure?: string; adults?: string; children?: string }>();
  const { t, i18n } = useTranslation();
  const { Colors } = useTheme();
  const client = useQueryClient();
  const [includeClosed, setIncludeClosed] = useState(false);
  const [adding, setAdding] = useState(Boolean(params.arrival));
  const [arrival, setArrival] = useState(params.arrival ?? "");
  const [departure, setDeparture] = useState(params.departure ?? "");
  const [adults, setAdults] = useState(params.adults ?? "1");
  const [children, setChildren] = useState(params.children ?? "0");
  const [contactName, setContactName] = useState("");
  const [phone, setPhone] = useState("");
  const [email, setEmail] = useState("");
  const [note, setNote] = useState("");
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const list = useQuery({
    queryKey: [...waitlistQueryKey, "list", includeClosed],
    queryFn: () => reservationWaitlistService.list(includeClosed),
  });
  const refresh = () => client.invalidateQueries({ queryKey: waitlistQueryKey });
  const join = useMutation({
    mutationFn: reservationWaitlistService.join,
    onSuccess: async () => {
      setAdding(false);
      setContactName("");
      setPhone("");
      setEmail("");
      setNote("");
      setMessage(t("reservationWorkflow.waitlist.saved"));
      await refresh();
    },
    onError: (failure) => setError(getUserFacingErrorMessage(failure, t("reservationWorkflow.waitlist.error"))),
  });
  const close = useMutation({
    mutationFn: reservationWaitlistService.close,
    onSuccess: refresh,
    onError: (failure) => setError(getUserFacingErrorMessage(failure, t("reservationWorkflow.waitlist.error"))),
  });

  function save() {
    setError("");
    setMessage("");
    const adultCount = Number(adults);
    const childCount = Number(children);
    if (arrival < getLocalDateKey() || !isStayPeriodValid(arrival, departure)
      || !Number.isInteger(adultCount) || adultCount < 1 || adultCount > 100
      || !Number.isInteger(childCount) || childCount < 0 || childCount > 100
      || !contactName.trim() || !(phone.trim() || email.trim())) {
      setError(t("reservationWorkflow.waitlist.required"));
      return;
    }
    join.mutate({ checkInDate: arrival, checkOutDate: departure, adultCount, childCount, contactName, phone, email, note });
  }

  function field(label: string, value: string, change: (text: string) => void, maxLength: number,
    keyboardType: "default" | "number-pad" | "phone-pad" | "email-address" = "default") {
    return <View style={styles.field}>
      <Text style={{ color: Colors.textPrimary, fontWeight: "600" }}>{label}</Text>
      <TextInput value={value} onChangeText={change} accessibilityLabel={label} maxLength={maxLength}
        keyboardType={keyboardType} autoCapitalize={keyboardType === "email-address" ? "none" : "sentences"}
        style={[styles.input, { backgroundColor: Colors.screenBackground, borderColor: Colors.divider, color: Colors.textPrimary }]} />
    </View>;
  }

  return <ScrollView style={{ backgroundColor: Colors.screenBackground }} contentContainerStyle={styles.content} keyboardShouldPersistTaps="handled">
    <Text style={[styles.title, { color: Colors.textPrimary }]}>{t("reservationWorkflow.waitlist.title")}</Text>
    <Text style={{ color: Colors.textSecondary }}>{t("reservationWorkflow.waitlist.description")}</Text>
    {error ? <Text accessibilityRole="alert" style={{ color: Colors.error }}>{error}</Text> : null}
    {message ? <Text accessibilityRole="alert" style={{ color: Colors.success }}>{message}</Text> : null}
    <FilterChip label={t("reservationWorkflow.waitlist.add")} selected={adding} onPress={() => {
      setError("");
      setMessage("");
      setAdding((current) => !current);
    }} />
    {adding ? <View style={[styles.card, { backgroundColor: Colors.background, borderColor: Colors.divider }]}>
      <View style={styles.row}>
        <DateField label={t("reservationWorkflow.filters.from")} required value={arrival} onChange={setArrival}
          minimumDate={new Date()} containerStyle={styles.field} />
        <DateField label={t("reservationWorkflow.filters.to")} required value={departure} onChange={setDeparture}
          minimumDate={new Date()} containerStyle={styles.field} />
      </View>
      <View style={styles.row}>
        {field(t("reservationWorkflow.waitlist.adults"), adults, setAdults, 3, "number-pad")}
        {field(t("reservationWorkflow.waitlist.children"), children, setChildren, 3, "number-pad")}
      </View>
      {field(t("reservationWorkflow.booking.holder"), contactName, setContactName, 120)}
      {field(t("reservationWorkflow.booking.phone"), phone, setPhone, 40, "phone-pad")}
      {field(t("reservationWorkflow.booking.email"), email, setEmail, 160, "email-address")}
      {field(t("reservationWorkflow.booking.specialRequests"), note, setNote, 300)}
      <PrimaryButton label={t("reservationWorkflow.waitlist.save")} onPress={save} icon="Save" loading={join.isPending} />
    </View> : null}
    <FilterChip label={t("reservationWorkflow.waitlist.showHistory")} selected={includeClosed}
      onPress={() => setIncludeClosed((current) => !current)} />
    {list.isPending ? <ActivityIndicator color={Colors.primary} /> : null}
    {list.isError ? <PrimaryButton label={t("reservationWorkflow.common.retry")} icon="RefreshCw"
      onPress={() => void list.refetch()} /> : null}
    {list.data?.length === 0 ? <Text style={{ color: Colors.textSecondary }}>{t("reservationWorkflow.waitlist.empty")}</Text> : null}
    {list.data?.map((entry) => {
      const past = entry.checkInDate < getLocalDateKey();
      return <View key={entry.id} style={[styles.card, { backgroundColor: Colors.background, borderColor: Colors.divider }]}>
        <Text style={[styles.entryTitle, { color: Colors.textPrimary }]}>{entry.contactName}</Text>
        <Text style={{ color: Colors.textSecondary }}>
          {formatDateKey(entry.checkInDate, i18n.language)} – {formatDateKey(entry.checkOutDate, i18n.language)}
          {" · "}{entry.adultCount + entry.childCount} {t("reservationWorkflow.waitlist.guests")}
        </Text>
        <Text style={{ color: Colors.textSecondary }}>{[entry.phone, entry.email].filter(Boolean).join(" · ")}</Text>
        {entry.note ? <Text style={{ color: Colors.textSecondary }}>{entry.note}</Text> : null}
        {entry.reservationId ? <PrimaryButton label={t("reservationWorkflow.waitlist.openBooking")} icon="ChevronRight"
          onPress={() => router.push({ pathname: "/(home)/reservations/[id]", params: { id: String(entry.reservationId) } })} /> : null}
        {!entry.reservationId && (entry.closedAt || past)
          ? <Text style={{ color: Colors.textSecondary }}>{t("reservationWorkflow.waitlist.closed")}</Text> : null}
        {!entry.closedAt && !past ? <View style={styles.row}>
          <PrimaryButton label={t("reservationWorkflow.waitlist.findRooms")} icon="ChevronRight" onPress={() =>
            router.push({ pathname: "/(home)/reservations/addReservation", params: { waitlistId: String(entry.id) } })} />
          <FilterChip label={t("reservationWorkflow.waitlist.close")} selected={false} onPress={() => {
            if (!close.isPending) {
              setError("");
              close.mutate(entry.id);
            }
          }} />
        </View> : null}
      </View>;
    })}
  </ScrollView>;
}

const styles = StyleSheet.create({
  content: { padding: 18, gap: 12, width: "100%", maxWidth: 740, alignSelf: "center" },
  title: { fontSize: 25, fontWeight: "700" },
  entryTitle: { fontSize: 17, fontWeight: "700" },
  input: { height: 44, borderWidth: 1, borderRadius: 10, paddingHorizontal: 10 },
  field: { minWidth: 0, flex: 1, gap: 5 },
  card: { borderWidth: 1, borderRadius: 12, padding: 15, gap: 12 },
  row: { flexDirection: "row", alignItems: "center", flexWrap: "wrap", gap: 10 },
});
