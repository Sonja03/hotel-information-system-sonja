import { reservationExtrasService, reservationSalesQueryKeys } from "@/src/api/services/reservationSalesService";
import { PrimaryButton } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import { formatMoney } from "@/src/components/screens/ReservationWorkflowScreen/reservationWorkflowHelpers";
import { useTheme } from "@/src/providers/ThemeProvider";
import { CancellationQuote } from "@/src/types/types";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { useMutation, useQuery } from "@tanstack/react-query";
import { router } from "expo-router";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, Text, View } from "react-native";
import { GuestEmailResult, SalesMessage, SalesRow, SalesSection } from "./SalesUi";

/** What the hotel keeps, returns and still claims if the reservation is closed now. */
export function ReservationCancellationQuote({ quote, loading, failed }: {
  quote?: CancellationQuote; loading: boolean; failed: boolean;
}) {
  const { t } = useTranslation();
  const { Colors } = useTheme();
  if (loading) {
    return <ActivityIndicator color={Colors.primary} />;
  }
  if (failed || !quote) {
    return <SalesMessage tone="error" text={t("reservationSales.cancellation.quoteError")} />;
  }
  return <SettlementRows quote={quote} />;
}

function SettlementRows({ quote }: { quote: CancellationQuote }) {
  const { t } = useTranslation();
  const { Colors } = useTheme();
  const currency = t("reservationWorkflow.common.currency");
  return <View style={{ gap: 6 }}>
    <Text style={{ color: Colors.textSecondary }}>{quote.terms ?? t("reservationSales.cancellation.noTerms")}</Text>
    {quote.freeOfCharge
      ? <Text style={{ color: Colors.success, fontWeight: "700" }}>{t("reservationSales.cancellation.free")}</Text>
      : <SalesRow label={t("reservationSales.cancellation.penalty", { percent: quote.penaltyPercent })}
        value={formatMoney(quote.penaltyAmount, currency)} strong color={Colors.error} />}
    <SalesRow label={t("reservationSales.cancellation.total")} value={formatMoney(quote.reservationTotal, currency)} />
    <SalesRow label={t("reservationSales.cancellation.paid")} value={formatMoney(quote.netPaid, currency)} />
    <SalesRow label={t("reservationSales.cancellation.retained")} value={formatMoney(quote.retainedAmount, currency)} />
    <SalesRow label={t("reservationSales.cancellation.refund")} value={formatMoney(quote.refundDue, currency)} strong />
    {quote.debt > 0 ? <SalesRow label={t("reservationSales.cancellation.debt")} value={formatMoney(quote.debt, currency)} strong color={Colors.error} /> : null}
    {quote.payers.length > 1 ? <View style={{ gap: 6, marginTop: 4 }}>
      <Text style={{ color: Colors.textPrimary, fontWeight: "700" }}>{t("reservationSales.cancellation.perPayer")}</Text>
      {quote.payers.map((payer) => <View key={payer.payerId ?? "single"}
        style={{ borderTopWidth: 1, borderColor: Colors.divider, paddingTop: 6, gap: 3 }}>
        <Text style={{ color: Colors.textPrimary, fontWeight: "700" }}>{payer.name}</Text>
        <SalesRow label={t("reservationSales.cancellation.share")} value={formatMoney(payer.penaltyShare, currency)} />
        <SalesRow label={t("reservationSales.cancellation.paid")} value={formatMoney(payer.paid, currency)} />
        {payer.refundDue > 0 ? <SalesRow label={t("reservationSales.cancellation.refund")} value={formatMoney(payer.refundDue, currency)} strong /> : null}
        {payer.debt > 0 ? <SalesRow label={t("reservationSales.cancellation.debt")} value={formatMoney(payer.debt, currency)} strong color={Colors.error} /> : null}
        {payer.refundDue === 0 && payer.debt === 0 ? <Text style={{ color: Colors.success }}>{t("reservationSales.cancellation.payerSettled")}</Text> : null}
      </View>)}
    </View> : null}
  </View>;
}

export function ReservationSettlementSection({ reservationId }: { reservationId: number }) {
  const { t } = useTranslation();
  const { Colors } = useTheme();
  const quote = useQuery({
    queryKey: reservationSalesQueryKeys.cancellationQuote(reservationId, "settled"),
    queryFn: () => reservationExtrasService.cancellationQuote(reservationId, "CANCELLED"),
  });
  return <SalesSection title={t("reservationSales.cancellation.settlementTitle")}>
    {quote.isPending ? <ActivityIndicator color={Colors.primary} /> : null}
    {quote.data ? <SettlementRows quote={quote.data} /> : null}
    {quote.isError ? <SalesMessage tone="error" text={t("reservationSales.cancellation.quoteError")} /> : null}
    {quote.data && (quote.data.refundDue > 0 || quote.data.debt > 0)
      ? <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.cancellation.ledgerHint")}</Text> : null}
    <PrimaryButton label={t("paymentWorkflow.navigation.title")} icon="ChevronRight"
      onPress={() => router.push({ pathname: "/reservations/[id]/payments", params: { id: String(reservationId) } })} />
  </SalesSection>;
}

export function ReservationEmailSection({ reservationId, hasEmail }: { reservationId: number; hasEmail: boolean }) {
  const { t } = useTranslation();
  const { Colors } = useTheme();
  const [error, setError] = useState("");
  const emails = useQuery({
    queryKey: reservationSalesQueryKeys.reservationEmails(reservationId),
    queryFn: () => reservationExtrasService.emails(reservationId),
  });
  const send = useMutation({
    mutationFn: reservationExtrasService.sendConfirmation,
    onSuccess: () => { setError(""); void emails.refetch(); },
    onError: (cause) => setError(getUserFacingErrorMessage(cause, t("reservationSales.email.sendError"))),
  });
  return <SalesSection title={t("reservationSales.email.confirmationTitle")}>
    <Text style={{ color: Colors.textSecondary }}>
      {hasEmail ? t("reservationSales.email.confirmationHint") : t("reservationSales.email.noContactEmail")}
    </Text>
    {error ? <SalesMessage tone="error" text={error} /> : null}
    <PrimaryButton label={t("reservationSales.email.sendConfirmation")} icon="ChevronRight" disabled={!hasEmail}
      loading={send.isPending} onPress={() => send.mutate(reservationId)} />
    {emails.data?.map((email) => <GuestEmailResult key={email.emailId} email={email} />)}
  </SalesSection>;
}
