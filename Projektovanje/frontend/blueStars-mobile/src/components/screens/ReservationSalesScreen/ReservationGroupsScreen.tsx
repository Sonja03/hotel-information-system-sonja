import { reservationGroupService, reservationSalesQueryKeys } from "@/src/api/services/reservationSalesService";
import { FilterChip, PrimaryButton } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import { formatDateKey, formatMoney } from "@/src/components/screens/ReservationWorkflowScreen/reservationWorkflowHelpers";
import { useTheme } from "@/src/providers/ThemeProvider";
import { ReservationGroupStatus } from "@/src/types/types";
import { useQuery } from "@tanstack/react-query";
import { router } from "expo-router";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, Pressable, RefreshControl, ScrollView, Text } from "react-native";
import { SalesMessage, salesStyles } from "./SalesUi";

export const groupStatusColor = (status: ReservationGroupStatus, colors: { success: string; error: string; accent: string; primary: string }) =>
  status === "CONFIRMED" ? colors.success : status === "NEEDS_REVIEW" ? colors.error : status === "RELEASED" ? colors.accent : colors.primary;

export default function ReservationGroupsScreen() {
  const { t, i18n } = useTranslation();
  const { Colors } = useTheme();
  const [includeClosed, setIncludeClosed] = useState(false);
  const groups = useQuery({
    queryKey: [...reservationSalesQueryKeys.groups, "list", includeClosed],
    queryFn: () => reservationGroupService.list(includeClosed),
  });

  return <ScrollView style={{ backgroundColor: Colors.screenBackground }} contentContainerStyle={salesStyles.content}
    refreshControl={<RefreshControl refreshing={groups.isRefetching} onRefresh={() => void groups.refetch()} tintColor={Colors.primary} />}>
    <Text style={[salesStyles.title, { color: Colors.textPrimary }]}>{t("reservationSales.groups.title")}</Text>
    <Text style={[salesStyles.subtitle, { color: Colors.textSecondary }]}>{t("reservationSales.groups.description")}</Text>
    <PrimaryButton label={t("reservationSales.groups.new")} icon="Plus" onPress={() => router.push("/(home)/reservations/groups/new")} />
    <FilterChip label={t("reservationSales.groups.showClosed")} selected={includeClosed}
      onPress={() => setIncludeClosed((current) => !current)} />
    {groups.isPending ? <ActivityIndicator color={Colors.primary} /> : null}
    {groups.isError ? <SalesMessage tone="error" text={t("reservationSales.groups.loadError")} /> : null}
    {groups.data?.length === 0 ? <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.groups.empty")}</Text> : null}
    {groups.data?.map((group) => <Pressable key={group.groupId} accessibilityRole="button" accessibilityLabel={group.name}
      onPress={() => router.push({ pathname: "/(home)/reservations/groups/[groupId]", params: { groupId: String(group.groupId) } })}
      style={[salesStyles.card, { backgroundColor: Colors.background, borderColor: Colors.divider }]}>
      <Text style={[salesStyles.cardTitle, { color: Colors.textPrimary }]}>{group.name}</Text>
      <Text style={{ color: groupStatusColor(group.status, Colors), fontWeight: "700" }}>
        {t(`reservationSales.groups.status.${group.status}`)}
      </Text>
      <Text style={{ color: Colors.textSecondary }}>
        {group.groupCode} · {formatDateKey(group.checkInDate, i18n.language)} – {formatDateKey(group.checkOutDate, i18n.language)}
      </Text>
      <Text style={{ color: Colors.textSecondary }}>
        {t("reservationSales.groups.summary", { rooms: group.roomCount, guests: group.guestCount })}
        {group.totalDue !== null ? ` · ${formatMoney(group.totalDue, t("reservationWorkflow.common.currency"))}` : ""}
      </Text>
      {group.blockExpiresAt && (group.status === "BLOCKED" || group.status === "NEEDS_REVIEW") ? <Text style={{ color: Colors.textSecondary }}>
        {t("reservationSales.groups.blockUntil", { date: new Date(group.blockExpiresAt).toLocaleString(i18n.language) })}
      </Text> : null}
    </Pressable>)}
  </ScrollView>;
}
