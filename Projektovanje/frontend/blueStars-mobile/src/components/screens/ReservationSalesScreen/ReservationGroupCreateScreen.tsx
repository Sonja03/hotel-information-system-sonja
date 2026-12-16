import { reservationGroupService, reservationSalesQueryKeys } from "@/src/api/services/reservationSalesService";
import { DateField } from "@/src/components/molecules/DateField/DateField";
import { PrimaryButton } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import { getLocalDateKey, isStayPeriodValid } from "@/src/components/screens/ReservationWorkflowScreen/reservationWorkflowHelpers";
import { useTheme } from "@/src/providers/ThemeProvider";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { router } from "expo-router";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ScrollView, Text } from "react-native";
import { GroupRoomPicker, GroupRoomSelection, toGroupRoomRequest } from "./GroupRoomPicker";
import { SalesField, SalesMessage, SalesSection, salesStyles } from "./SalesUi";

export default function ReservationGroupCreateScreen() {
  const { t } = useTranslation();
  const { Colors } = useTheme();
  const client = useQueryClient();
  const [name, setName] = useState("");
  const [contactName, setContactName] = useState("");
  const [phone, setPhone] = useState("");
  const [email, setEmail] = useState("");
  const [note, setNote] = useState("");
  const [arrival, setArrival] = useState("");
  const [departure, setDeparture] = useState("");
  const [rooms, setRooms] = useState<GroupRoomSelection[]>([]);
  const [error, setError] = useState("");
  const create = useMutation({
    mutationFn: reservationGroupService.create,
    onSuccess: (group) => {
      void client.invalidateQueries({ queryKey: reservationSalesQueryKeys.groups });
      router.replace({ pathname: "/(home)/reservations/groups/[groupId]", params: { groupId: String(group.groupId) } });
    },
    onError: (cause) => setError(getUserFacingErrorMessage(cause, t("reservationSales.groups.createError"))),
  });

  const changeDates = (nextArrival: string, nextDeparture: string) => {
    setArrival(nextArrival);
    setDeparture(nextDeparture);
    setRooms([]);
  };

  const save = () => {
    setError("");
    if (!name.trim() || !contactName.trim() || !(phone.trim() || email.trim())) {
      setError(t("reservationSales.groups.contactRequired"));
      return;
    }
    if (email.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim())) {
      setError(t("reservationWorkflow.booking.invalidEmail"));
      return;
    }
    if (arrival < getLocalDateKey() || !isStayPeriodValid(arrival, departure)) {
      setError(t("reservationWorkflow.validation.period"));
      return;
    }
    const requests = rooms.map(toGroupRoomRequest);
    if (requests.length === 0) {
      setError(t("reservationSales.groups.chooseRooms"));
      return;
    }
    if (requests.some((item) => item === null)) {
      setError(t("reservationSales.groups.roomGuestsInvalid"));
      return;
    }
    create.mutate({
      name: name.trim(), contactName: contactName.trim(), contactPhone: phone.trim() || undefined,
      contactEmail: email.trim() || undefined, checkInDate: arrival, checkOutDate: departure,
      note: note.trim() || undefined, rooms: requests.filter((item) => item !== null),
    });
  };

  return <ScrollView style={{ backgroundColor: Colors.screenBackground }} contentContainerStyle={salesStyles.content}
    keyboardShouldPersistTaps="handled">
    <Text style={[salesStyles.title, { color: Colors.textPrimary }]}>{t("reservationSales.groups.newTitle")}</Text>
    <Text style={[salesStyles.subtitle, { color: Colors.textSecondary }]}>{t("reservationSales.groups.newHint")}</Text>
    {error ? <SalesMessage tone="error" text={error} /> : null}
    <SalesSection title={t("reservationSales.groups.dossier")}>
      <SalesField label={t("reservationSales.groups.name")} value={name} onChangeText={setName} maxLength={120} />
      <SalesField label={t("reservationSales.groups.contactName")} value={contactName} onChangeText={setContactName} maxLength={120} />
      <SalesField label={t("reservationWorkflow.booking.phone")} value={phone} onChangeText={setPhone} maxLength={40} keyboardType="phone-pad" />
      <SalesField label={t("reservationWorkflow.booking.email")} value={email} onChangeText={setEmail} maxLength={160} keyboardType="email-address" />
      <SalesField label={t("reservationWorkflow.create.note")} value={note} onChangeText={setNote} maxLength={300} multiline />
    </SalesSection>
    <SalesSection title={t("reservationWorkflow.detail.stay")}>
      <DateField label={t("reservationWorkflow.create.checkIn")} required value={arrival} minimumDate={new Date()}
        onChange={(value) => changeDates(value, departure)} />
      <DateField label={t("reservationWorkflow.create.checkOut")} required value={departure} minimumDate={new Date()}
        onChange={(value) => changeDates(arrival, value)} />
    </SalesSection>
    <SalesSection title={t("reservationSales.groups.roomsTitle", { count: rooms.length })}>
      <GroupRoomPicker checkInDate={arrival} checkOutDate={departure} selection={rooms} onChange={setRooms} />
    </SalesSection>
    <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.groups.blockHint")}</Text>
    <PrimaryButton label={t("reservationSales.groups.block")} icon="Save" loading={create.isPending} onPress={save} />
  </ScrollView>;
}
