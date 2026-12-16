import { reservationGroupService, reservationSalesQueryKeys } from "@/src/api/services/reservationSalesService";
import { reservationWorkflowQueryKeys } from "@/src/api/services/reservationWorkflowService";
import { InvalidRouteState } from "@/src/components/screens/InvalidRouteState";
import { PrimaryButton, ReservationStatusBadge } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import { formatDateKey, formatMoney, isValidDecimalAmount, normalizeDecimalInput } from "@/src/components/screens/ReservationWorkflowScreen/reservationWorkflowHelpers";
import { useTheme } from "@/src/providers/ThemeProvider";
import { ReservationGroup } from "@/src/types/types";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { parsePositiveId } from "@/src/util/idParams";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { isAxiosError } from "axios";
import { router, useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, RefreshControl, ScrollView, Text, View } from "react-native";
import { GroupRoomPicker, GroupRoomSelection, toGroupRoomRequest } from "./GroupRoomPicker";
import { groupStatusColor } from "./ReservationGroupsScreen";
import { OutlineButton, SalesField, SalesMessage, SalesRow, SalesSection, salesStyles } from "./SalesUi";

export default function ReservationGroupDetailScreen() {
  const params = useLocalSearchParams<{ groupId?: string }>();
  const groupId = parsePositiveId(params.groupId);
  const { t, i18n } = useTranslation();
  const { Colors } = useTheme();
  const client = useQueryClient();
  const [deposit, setDeposit] = useState("");
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [adding, setAdding] = useState(false);
  const [newRooms, setNewRooms] = useState<GroupRoomSelection[]>([]);
  const [releasing, setReleasing] = useState(false);
  const [releaseReason, setReleaseReason] = useState("");
  const group = useQuery({
    queryKey: reservationSalesQueryKeys.group(groupId ?? 0),
    queryFn: () => reservationGroupService.find(groupId!),
    enabled: groupId !== null,
  });
  const normalizedDeposit = normalizeDecimalInput(deposit);
  const depositValid = !normalizedDeposit || isValidDecimalAmount(normalizedDeposit);
  const open = group.data?.status === "BLOCKED" || group.data?.status === "NEEDS_REVIEW";
  const quote = useQuery({
    queryKey: reservationSalesQueryKeys.groupQuote(groupId ?? 0, normalizedDeposit),
    queryFn: () => reservationGroupService.quote(groupId!, normalizedDeposit || undefined),
    enabled: groupId !== null && open && depositValid,
  });
  const update = (next: ReservationGroup) => {
    client.setQueryData(reservationSalesQueryKeys.group(next.groupId), next);
    void client.invalidateQueries({ queryKey: reservationSalesQueryKeys.groups });
    if (next.status === "BLOCKED" || next.status === "NEEDS_REVIEW") {
      void quote.refetch();
    }
  };
  const failure = (cause: unknown) => {
    setMessage("");
    const code = isAxiosError(cause) ? cause.response?.data?.code : undefined;
    setError(code === "RESERVATION_PRICE_CHANGED" ? t("reservationSales.groups.priceChanged")
      : getUserFacingErrorMessage(cause, t("reservationSales.groups.actionError")));
  };
  const confirm = useMutation({
    mutationFn: reservationGroupService.confirm,
    onSuccess: (next) => {
      update(next);
      void client.invalidateQueries({ queryKey: reservationWorkflowQueryKeys.root });
      if (next.status === "CONFIRMED") {
        setError("");
        setMessage(t("reservationSales.groups.confirmed", { count: next.roomCount }));
      } else {
        setMessage("");
        setError(t("reservationSales.groups.backToReview"));
      }
    },
    onError: failure,
  });
  const removeRoom = useMutation({ mutationFn: reservationGroupService.removeRoom, onSuccess: update, onError: failure });
  const addRoom = useMutation({ mutationFn: reservationGroupService.addRoom, onError: failure });
  const release = useMutation({
    mutationFn: reservationGroupService.release,
    onSuccess: (next) => { update(next); setReleasing(false); setReleaseReason(""); },
    onError: failure,
  });

  if (groupId === null) {
    return <InvalidRouteState fallbackHref="/(home)/reservations/groups" />;
  }
  if (group.isPending) {
    return <View style={[salesStyles.screen, { justifyContent: "center", backgroundColor: Colors.screenBackground }]}><ActivityIndicator color={Colors.primary} /></View>;
  }
  if (group.isError || !group.data) {
    return <View style={[salesStyles.content, { backgroundColor: Colors.screenBackground }]}>
      <SalesMessage tone="error" text={t("reservationSales.groups.loadError")} />
      <PrimaryButton label={t("reservationWorkflow.common.retry")} icon="RefreshCw" onPress={() => void group.refetch()} />
    </View>;
  }
  const data = group.data;
  const currency = t("reservationWorkflow.common.currency");

  const submitConfirm = () => {
    setError("");
    if (!depositValid) {
      setError(t("reservationWorkflow.validation.deposit"));
      return;
    }
    confirm.mutate({ groupId, request: {
      ...(normalizedDeposit && Number(normalizedDeposit) > 0 ? { depositPerRoom: normalizedDeposit } : {}),
      ...(quote.data?.allAvailable ? { expectedTotal: quote.data.totalDue.toFixed(2) } : {}),
      expectedVersion: data.version,
    } });
  };

  const submitNewRooms = async () => {
    const requests = newRooms.map(toGroupRoomRequest);
    if (requests.length === 0 || requests.some((item) => item === null)) {
      setError(t("reservationSales.groups.roomGuestsInvalid"));
      return;
    }
    setError("");
    let latest: ReservationGroup | undefined;
    for (const room of requests) {
      if (!room) continue;
      try {
        latest = await addRoom.mutateAsync({ groupId, room });
      } catch {
        break;
      }
    }
    if (latest) update(latest);
    setNewRooms([]);
    setAdding(false);
  };

  return <ScrollView style={{ backgroundColor: Colors.screenBackground }} contentContainerStyle={salesStyles.content}
    keyboardShouldPersistTaps="handled"
    refreshControl={<RefreshControl refreshing={group.isRefetching} onRefresh={() => { void group.refetch(); void quote.refetch(); }} tintColor={Colors.primary} />}>
    <Text style={[salesStyles.title, { color: Colors.textPrimary }]}>{data.name}</Text>
    <Text style={{ color: groupStatusColor(data.status, Colors), fontWeight: "700" }}>{t(`reservationSales.groups.status.${data.status}`)}</Text>
    {error ? <SalesMessage tone="error" text={error} /> : null}
    {message ? <SalesMessage tone="success" text={message} /> : null}
    {data.status === "NEEDS_REVIEW" && data.reviewReason ? <SalesMessage tone="error" text={`${t("reservationSales.groups.reviewReason")}: ${data.reviewReason}`} /> : null}
    <SalesSection title={t("reservationSales.groups.dossier")}>
      <SalesRow label={t("reservationSales.groups.code")} value={data.groupCode} />
      <SalesRow label={t("reservationSales.groups.contactName")} value={data.contactName} />
      {data.contactPhone ? <SalesRow label={t("reservationWorkflow.booking.phone")} value={data.contactPhone} /> : null}
      {data.contactEmail ? <SalesRow label={t("reservationWorkflow.booking.email")} value={data.contactEmail} /> : null}
      <SalesRow label={t("reservationWorkflow.detail.stay")}
        value={`${formatDateKey(data.checkInDate, i18n.language)} – ${formatDateKey(data.checkOutDate, i18n.language)} (${data.nights})`} />
      <SalesRow label={t("reservationSales.groups.guests")} value={String(data.guestCount)} />
      {open && data.blockExpiresAt ? <SalesRow label={t("reservationSales.groups.blockUntilLabel")} value={new Date(data.blockExpiresAt).toLocaleString(i18n.language)} /> : null}
      {data.status === "RELEASED" && data.reviewReason ? <Text style={{ color: Colors.textSecondary }}>{data.reviewReason}</Text> : null}
      {data.totalDue !== null ? <SalesRow label={t("reservationWorkflow.detail.total")} value={formatMoney(data.totalDue, currency)} strong /> : null}
      {data.note ? <Text style={{ color: Colors.textSecondary }}>{data.note}</Text> : null}
    </SalesSection>
    <SalesSection title={t("reservationSales.groups.roomsTitle", { count: data.roomCount })}>
      {data.rooms.map((room) => {
        const roomQuote = quote.data?.rooms.find((item) => item.apartmentId === room.apartmentId);
        return <View key={room.groupRoomId} style={[salesStyles.card, { borderColor: room.available ? Colors.divider : Colors.error }]}>
          <Text style={[salesStyles.cardTitle, { color: Colors.textPrimary }]}>{room.apartmentName}</Text>
          <Text style={{ color: Colors.textSecondary }}>
            {room.apartmentTypeName} · {t("reservationWorkflow.create.guestSummary", { adults: room.adultCount, children: room.childCount })} · {room.ratePlanName}
          </Text>
          {!room.available ? <Text style={{ color: Colors.error, fontWeight: "700" }}>{t("reservationSales.groups.roomUnavailable")}</Text> : null}
          {roomQuote?.pricing ? <Text style={{ color: Colors.textSecondary }}>{formatMoney(roomQuote.pricing.totalDue, currency)}</Text> : null}
          {room.reservationId ? <>
            {room.reservationStatus ? <ReservationStatusBadge status={room.reservationStatus} /> : null}
            <OutlineButton label={`${t("reservationWorkflow.waitlist.openBooking")} · ${room.confirmationCode}`}
              onPress={() => router.push({ pathname: "/(home)/reservations/[id]", params: { id: String(room.reservationId) } })} />
          </> : null}
          {open && data.rooms.length > 1 ? <OutlineButton danger label={t("reservationSales.groups.removeRoom")}
            onPress={() => removeRoom.mutate({ groupId, groupRoomId: room.groupRoomId })} /> : null}
        </View>;
      })}
      {open ? <OutlineButton label={adding ? t("reservationWorkflow.common.back") : t("reservationSales.groups.addRooms")}
        onPress={() => { setAdding(!adding); setNewRooms([]); }} /> : null}
      {open && adding ? <>
        <GroupRoomPicker checkInDate={data.checkInDate} checkOutDate={data.checkOutDate}
          excludedIds={data.rooms.map((room) => room.apartmentId)} selection={newRooms} onChange={setNewRooms} />
        <PrimaryButton label={t("reservationSales.groups.addSelected", { count: newRooms.length })} icon="Plus"
          loading={addRoom.isPending} disabled={newRooms.length === 0} onPress={() => void submitNewRooms()} />
      </> : null}
    </SalesSection>
    {open ? <SalesSection title={t("reservationSales.groups.confirmTitle")}>
      <SalesField label={t("reservationSales.groups.depositPerRoom")} value={deposit} onChangeText={setDeposit} keyboardType="decimal-pad" maxLength={12} />
      {quote.isFetching ? <ActivityIndicator color={Colors.primary} /> : null}
      {quote.data ? <SalesRow label={t("reservationSales.groups.quoteTotal")} value={formatMoney(quote.data.totalDue, currency)} strong /> : null}
      {quote.data && !quote.data.allAvailable ? <SalesMessage tone="error" text={t("reservationSales.groups.someUnavailable")} /> : null}
      <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.groups.confirmHint")}</Text>
      <PrimaryButton label={t("reservationSales.groups.confirm")} icon="ClipboardCheck" loading={confirm.isPending} onPress={submitConfirm} />
      {!releasing ? <OutlineButton danger label={t("reservationSales.groups.release")} onPress={() => setReleasing(true)} /> : <>
        <SalesField label={t("reservationSales.groups.releaseReason")} value={releaseReason} onChangeText={setReleaseReason} maxLength={300} multiline />
        <View style={salesStyles.wrap}>
          <OutlineButton label={t("reservationWorkflow.common.back")} onPress={() => setReleasing(false)} />
          <OutlineButton danger label={t("reservationSales.groups.confirmRelease")} disabled={!releaseReason.trim()}
            onPress={() => release.mutate({ groupId, reason: releaseReason.trim() })} />
        </View>
      </>}
    </SalesSection> : null}
  </ScrollView>;
}
