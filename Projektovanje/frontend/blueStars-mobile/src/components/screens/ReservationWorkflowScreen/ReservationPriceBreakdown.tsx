import { formatMoney } from "./reservationWorkflowHelpers";
import { useTheme } from "@/src/providers/ThemeProvider";
import { ReservationPricing } from "@/src/types/types";
import { useTranslation } from "react-i18next";
import { StyleSheet, Text, View } from "react-native";

export function ReservationPriceBreakdown({ pricing }: { pricing: ReservationPricing }) {
  const { t, i18n } = useTranslation();
  const currency = t("reservationWorkflow.common.currency");
  const money = (amount: number) => formatMoney(amount, currency);
  return (
    <View style={styles.rows}>
      <PriceRow label={t("reservationWorkflow.detail.accommodation")} value={money(pricing.accommodationTotal)} />
      <PriceRow label={pricing.ratePlanName} value={money(pricing.boardTotal)} />
      {pricing.packageName && <PriceRow label={pricing.packageName} value={money(pricing.packageTotal)} />}
      {pricing.extraServices.map((item, index) => (
        <PriceRow key={item.reservationExtraServiceId ?? index}
          label={`${item.serviceName} × ${item.quantity}`} value={money(item.total)} />
      ))}
      {pricing.promotionDiscount > 0 && <PriceRow label={t("reservationWorkflow.detail.promotion")}
        value={`−${money(pricing.promotionDiscount)}`} />}
      {pricing.voucherAmount > 0 && <PriceRow label={t("reservationWorkflow.detail.voucher")}
        value={`−${money(pricing.voucherAmount)}`} />}
      <PriceRow label={t("reservationWorkflow.detail.total")} value={money(pricing.totalDue)} emphasized />
      {pricing.depositRequired > 0 && <PriceRow label={t("reservationWorkflow.detail.deposit")}
        value={money(pricing.depositRequired)} />}
      {pricing.depositDueAt && <PriceRow label={t("reservationWorkflow.booking.depositDeadline")}
        value={new Intl.DateTimeFormat(i18n.language.startsWith("sr") ? "sr-Latn-BA" : "en-GB", {
          timeZone: "Europe/Sarajevo", dateStyle: "medium", timeStyle: "short",
        }).format(new Date(pricing.depositDueAt))} />}
    </View>
  );
}

function PriceRow({ label, value, emphasized }: { label: string; value: string; emphasized?: boolean }) {
  const { Colors } = useTheme();
  return (
    <View style={styles.row}>
      <Text style={[styles.label, { color: Colors.textSecondary }]}>{label}</Text>
      <Text style={[{ color: Colors.textPrimary }, emphasized && styles.emphasis]}>{value}</Text>
    </View>
  );
}

const styles = StyleSheet.create({
  rows: { gap: 9 },
  row: { flexDirection: "row", alignItems: "flex-start", justifyContent: "space-between", gap: 12 },
  label: { flex: 1 },
  emphasis: { fontWeight: "800", fontSize: 16 },
});
