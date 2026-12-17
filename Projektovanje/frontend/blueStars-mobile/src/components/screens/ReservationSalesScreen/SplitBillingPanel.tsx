import { reservationExtrasService, reservationSalesQueryKeys } from "@/src/api/services/reservationSalesService";
import { FilterChip, PrimaryButton } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import { formatPaymentAmount } from "@/src/components/screens/PaymentWorkflowScreen/paymentWorkflowHelpers";
import { useTheme } from "@/src/providers/ThemeProvider";
import { CHARGE_CATEGORIES, ChargeCategory, PayerType, ReservationPayer } from "@/src/types/types";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, Text, View } from "react-native";
import { OutlineButton, SalesField, SalesMessage, SalesRow, SalesSection, salesStyles } from "./SalesUi";

const PAYER_TYPES: PayerType[] = ["COMPANY", "GUEST", "AGENCY", "OTHER"];

export function usePayers(reservationId: number | null) {
  return useQuery({
    queryKey: reservationSalesQueryKeys.payers(reservationId ?? 0),
    queryFn: () => reservationExtrasService.payers(reservationId!),
    enabled: reservationId !== null,
  });
}

/** Payers of one reservation, which charges each of them covers and what each still owes. */
export function SplitBillingPanel({ reservationId, editable, onChanged }: {
  reservationId: number; editable: boolean; onChanged: () => void;
}) {
  const { t, i18n } = useTranslation();
  const { Colors } = useTheme();
  const client = useQueryClient();
  const payers = usePayers(reservationId);
  const split = useQuery({
    queryKey: reservationSalesQueryKeys.billSplit(reservationId),
    queryFn: () => reservationExtrasService.billSplit(reservationId),
  });
  const [adding, setAdding] = useState(false);
  const [name, setName] = useState("");
  const [payerType, setPayerType] = useState<PayerType>("COMPANY");
  const [taxId, setTaxId] = useState("");
  const [email, setEmail] = useState("");
  const [error, setError] = useState("");
  const refresh = () => {
    void client.invalidateQueries({ queryKey: reservationSalesQueryKeys.payers(reservationId) });
    void client.invalidateQueries({ queryKey: reservationSalesQueryKeys.billSplit(reservationId) });
    onChanged();
  };
  const failure = (cause: unknown) => setError(getUserFacingErrorMessage(cause, t("reservationSales.payers.error")));
  const addPayer = useMutation({
    mutationFn: reservationExtrasService.addPayer,
    onSuccess: () => { setAdding(false); setName(""); setTaxId(""); setEmail(""); setError(""); refresh(); },
    onError: failure,
  });
  const removePayer = useMutation({ mutationFn: reservationExtrasService.removePayer, onSuccess: refresh, onError: failure });
  const assign = useMutation({ mutationFn: reservationExtrasService.assignCharges, onSuccess: refresh, onError: failure });

  const owners = (): Partial<Record<ChargeCategory, number>> => {
    const result: Partial<Record<ChargeCategory, number>> = {};
    split.data?.payers.forEach((payer) => payer.categories.forEach((category) => {
      if (payer.payerId !== null) result[category] = payer.payerId;
    }));
    return result;
  };
  const assignCategory = (category: ChargeCategory, payer: ReservationPayer) =>
    assign.mutate({ reservationId, assignments: { ...owners(), [category]: payer.payerId } });

  const currency = t("reservationWorkflow.common.currency");
  const formatMoney = (value: number, unit: string) => formatPaymentAmount(value.toFixed(2), unit, i18n.language);
  const list = payers.data ?? [];

  return <SalesSection title={t("reservationSales.payers.title")}>
    <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.payers.hint")}</Text>
    {error ? <SalesMessage tone="error" text={error} /> : null}
    {split.isPending ? <ActivityIndicator color={Colors.primary} /> : null}
    {split.data ? <>
      {split.data.payers.map((payer) => <View key={payer.payerId ?? "single"} style={[salesStyles.card, { borderColor: Colors.divider }]}>
        <Text style={[salesStyles.cardTitle, { color: Colors.textPrimary }]}>
          {payer.name}{payer.primary && split.data.payers.length > 1 ? ` · ${t("reservationSales.payers.primary")}` : ""}
        </Text>
        <Text style={{ color: Colors.textSecondary }}>
          {payer.categories.map((category) => t(`reservationSales.payers.categories.${category}`)).join(", ") || "—"}
        </Text>
        <SalesRow label={t("reservationSales.payers.due")} value={formatMoney(payer.due, currency)} />
        <SalesRow label={t("reservationSales.payers.paid")} value={formatMoney(payer.paid, currency)} />
        <SalesRow label={t("reservationSales.payers.balance")} value={formatMoney(payer.balance, currency)} strong
          color={payer.balance > 0 ? Colors.error : payer.balance < 0 ? Colors.accent : Colors.success} />
        {editable && payer.payerId !== null && !payer.primary ? <OutlineButton danger label={t("reservationSales.payers.remove")}
          onPress={() => removePayer.mutate({ reservationId, payerId: payer.payerId! })} /> : null}
      </View>)}
      <SalesRow label={t("reservationSales.payers.total")} value={formatMoney(split.data.total, currency)} strong />
      {/* Open debts and refunds are summed per payer; they never offset each other. */}
      <SalesRow label={t("reservationSales.payers.openTotal")}
        value={formatMoney(split.data.payers.reduce((sum, payer) => sum + Math.max(0, payer.balance), 0), currency)} />
      {split.data.payers.some((payer) => payer.balance < 0) ? <SalesRow label={t("reservationSales.cancellation.refund")}
        value={formatMoney(split.data.payers.reduce((sum, payer) => sum + Math.max(0, -payer.balance), 0), currency)} /> : null}
      {!split.data.settled && split.data.balance === 0
        ? <SalesMessage tone="error" text={t("reservationSales.payers.unbalanced")} /> : null}
    </> : null}
    {editable && list.length > 1 ? <View style={{ gap: 8 }}>
      <Text style={{ color: Colors.textPrimary, fontWeight: "700" }}>{t("reservationSales.payers.assignTitle")}</Text>
      {CHARGE_CATEGORIES.map((category) => {
        const owner = split.data?.payers.find((payer) => payer.categories.includes(category))?.payerId;
        return <View key={category} style={{ gap: 4 }}>
          <Text style={{ color: Colors.textSecondary }}>
            {t(`reservationSales.payers.categories.${category}`)} · {formatMoney(split.data?.charges[category] ?? 0, currency)}
          </Text>
          <View style={salesStyles.wrap}>
            {list.map((payer) => <FilterChip key={payer.payerId} label={payer.name} selected={owner === payer.payerId}
              onPress={() => assignCategory(category, payer)} />)}
          </View>
        </View>;
      })}
    </View> : null}
    {editable ? <OutlineButton label={adding ? t("reservationWorkflow.common.back") : t("reservationSales.payers.add")}
      onPress={() => setAdding(!adding)} /> : null}
    {editable && adding ? <View style={{ gap: 8 }}>
      <View style={salesStyles.wrap}>
        {PAYER_TYPES.map((type) => <FilterChip key={type} label={t(`reservationSales.payers.types.${type}`)}
          selected={payerType === type} onPress={() => setPayerType(type)} />)}
      </View>
      <SalesField label={t("reservationSales.payers.name")} value={name} onChangeText={setName} maxLength={120} />
      <SalesField label={t("reservationSales.payers.taxId")} value={taxId} onChangeText={setTaxId} maxLength={40} />
      <SalesField label={t("reservationWorkflow.booking.email")} value={email} onChangeText={setEmail} maxLength={160} keyboardType="email-address" />
      {list.length === 0 ? <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.payers.firstIsPrimary")}</Text> : null}
      <PrimaryButton label={t("reservationSales.payers.save")} icon="Save" loading={addPayer.isPending} disabled={!name.trim()}
        onPress={() => addPayer.mutate({ reservationId, request: {
          name: name.trim(), payerType, taxId: taxId.trim() || undefined, email: email.trim() || undefined, primary: list.length === 0,
        } })} />
    </View> : null}
  </SalesSection>;
}
