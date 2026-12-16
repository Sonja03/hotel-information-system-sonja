import { reservationOfferService, reservationSalesQueryKeys } from "@/src/api/services/reservationSalesService";
import { FilterChip, PrimaryButton } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import { formatDateKey, formatMoney } from "@/src/components/screens/ReservationWorkflowScreen/reservationWorkflowHelpers";
import { useTheme } from "@/src/providers/ThemeProvider";
import { ReservationOfferStatus } from "@/src/types/types";
import { useQuery } from "@tanstack/react-query";
import { router } from "expo-router";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, Pressable, RefreshControl, ScrollView, Text, TextInput, View } from "react-native";
import { SalesMessage, salesStyles } from "./SalesUi";

const STATUSES: ReservationOfferStatus[] = ["DRAFT", "SENT", "ACCEPTED", "DECLINED", "EXPIRED"];

export default function ReservationOffersScreen() {
  const { t, i18n } = useTranslation();
  const { Colors } = useTheme();
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState<ReservationOfferStatus>();
  const offers = useQuery({
    queryKey: [...reservationSalesQueryKeys.offers, "list", query.trim(), status],
    queryFn: () => reservationOfferService.list({ query: query.trim() || undefined, status, page: 0, size: 50 }),
  });

  return <ScrollView style={{ backgroundColor: Colors.screenBackground }} contentContainerStyle={salesStyles.content}
    keyboardShouldPersistTaps="handled"
    refreshControl={<RefreshControl refreshing={offers.isRefetching} onRefresh={() => void offers.refetch()} tintColor={Colors.primary} />}>
    <Text style={[salesStyles.title, { color: Colors.textPrimary }]}>{t("reservationSales.offers.title")}</Text>
    <Text style={[salesStyles.subtitle, { color: Colors.textSecondary }]}>{t("reservationSales.offers.description")}</Text>
    <PrimaryButton label={t("reservationSales.offers.new")} icon="Plus"
      onPress={() => router.push({ pathname: "/(home)/reservations/addReservation", params: { mode: "offer" } })} />
    <TextInput value={query} onChangeText={setQuery} placeholder={t("reservationSales.offers.search")}
      placeholderTextColor={Colors.tertiary} accessibilityLabel={t("reservationSales.offers.search")} maxLength={120}
      style={[salesStyles.input, { color: Colors.textPrimary, borderColor: Colors.divider, backgroundColor: Colors.background }]} />
    <View style={salesStyles.wrap}>
      <FilterChip label={t("reservationSales.offers.allStatuses")} selected={!status} onPress={() => setStatus(undefined)} />
      {STATUSES.map((item) => <FilterChip key={item} label={t(`reservationSales.offers.status.${item}`)}
        selected={status === item} onPress={() => setStatus(item)} />)}
    </View>
    {offers.isPending ? <ActivityIndicator color={Colors.primary} /> : null}
    {offers.isError ? <SalesMessage tone="error" text={t("reservationSales.offers.loadError")} /> : null}
    {offers.data?.content.length === 0 ? <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.offers.empty")}</Text> : null}
    {offers.data?.content.map((offer) => {
      const cheapest = Math.min(...offer.options.map((option) => option.quotedTotal));
      const first = offer.options[0];
      return <Pressable key={offer.offerId} accessibilityRole="button" accessibilityLabel={offer.guestName}
        onPress={() => router.push({ pathname: "/(home)/reservations/offers/[offerId]", params: { offerId: String(offer.offerId) } })}
        style={[salesStyles.card, { backgroundColor: Colors.background, borderColor: Colors.divider }]}>
        <Text style={[salesStyles.cardTitle, { color: Colors.textPrimary }]}>{offer.guestName}</Text>
        <Text style={{ color: Colors.textSecondary }}>
          {offer.offerCode} · {t(`reservationSales.offers.status.${offer.status}`)}
          {offer.lapsed ? ` · ${t("reservationSales.offers.lapsed")}` : ""}
        </Text>
        {first ? <Text style={{ color: Colors.textSecondary }}>
          {formatDateKey(first.checkInDate, i18n.language)} – {formatDateKey(first.checkOutDate, i18n.language)}
          {" · "}{t("reservationSales.offers.optionCount", { count: offer.options.length })}
          {" · "}{t("reservationSales.offers.from", { amount: formatMoney(cheapest, t("reservationWorkflow.common.currency")) })}
        </Text> : null}
        <Text style={{ color: Colors.textSecondary }}>
          {t("reservationSales.offers.validUntil", { date: new Date(offer.validUntil).toLocaleString(i18n.language) })}
        </Text>
      </Pressable>;
    })}
  </ScrollView>;
}
