import { useTheme } from "@/src/providers/ThemeProvider";
import { GuestEmail } from "@/src/types/types";
import { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import { Pressable, StyleSheet, Text, TextInput, View } from "react-native";

export function SalesSection({ title, children }: { title: string; children: ReactNode }) {
  const { Colors } = useTheme();
  return <View style={[salesStyles.section, { backgroundColor: Colors.background, borderColor: Colors.divider }]}>
    <Text style={[salesStyles.sectionTitle, { color: Colors.textPrimary }]}>{title}</Text>
    <View style={salesStyles.sectionBody}>{children}</View>
  </View>;
}

export function SalesRow({ label, value, strong = false, color }: { label: string; value: string; strong?: boolean; color?: string }) {
  const { Colors } = useTheme();
  return <View style={salesStyles.row}>
    <Text style={[salesStyles.rowLabel, { color: Colors.textSecondary }]}>{label}</Text>
    <Text style={[salesStyles.rowValue, { color: color ?? Colors.textPrimary }, strong && salesStyles.strong]}>{value}</Text>
  </View>;
}

export function SalesField({ label, value, onChangeText, maxLength, keyboardType = "default", multiline = false }: {
  label: string; value: string; onChangeText: (value: string) => void; maxLength?: number;
  keyboardType?: "default" | "number-pad" | "decimal-pad" | "phone-pad" | "email-address"; multiline?: boolean;
}) {
  const { Colors } = useTheme();
  return <View style={salesStyles.field}>
    <Text style={[salesStyles.fieldLabel, { color: Colors.textSecondary }]}>{label}</Text>
    <TextInput value={value} onChangeText={onChangeText} maxLength={maxLength} keyboardType={keyboardType}
      multiline={multiline} accessibilityLabel={label}
      autoCapitalize={keyboardType === "email-address" ? "none" : "sentences"}
      style={[salesStyles.input, multiline && salesStyles.multiline,
        { color: Colors.textPrimary, borderColor: Colors.divider, backgroundColor: Colors.screenBackground }]} />
  </View>;
}

export function SalesMessage({ text, tone }: { text: string; tone: "error" | "success" | "info" }) {
  const { Colors } = useTheme();
  const color = tone === "error" ? Colors.error : tone === "success" ? Colors.success : Colors.textSecondary;
  return <View style={[salesStyles.message, { borderColor: color }]}>
    <Text accessibilityRole={tone === "info" ? undefined : "alert"} style={{ color }}>{text}</Text>
  </View>;
}

export function OutlineButton({ label, onPress, danger = false, disabled = false }: {
  label: string; onPress: () => void; danger?: boolean; disabled?: boolean;
}) {
  const { Colors } = useTheme();
  const color = danger ? Colors.deleteColor : Colors.textPrimary;
  return <Pressable accessibilityRole="button" accessibilityLabel={label} disabled={disabled} onPress={onPress}
    style={[salesStyles.outline, { borderColor: danger ? Colors.deleteColor : Colors.divider }, disabled && { opacity: 0.5 }]}>
    <Text style={{ color, fontWeight: "700" }}>{label}</Text>
  </Pressable>;
}

/** Delivery result of a guest e-mail, shown wherever offers or confirmations are sent. */
export function GuestEmailResult({ email }: { email: GuestEmail }) {
  const { Colors } = useTheme();
  const { t, i18n } = useTranslation();
  const color = email.status === "FAILED" ? Colors.error : email.status === "SENT" ? Colors.success : Colors.accent;
  return <View style={[salesStyles.emailRow, { borderColor: Colors.divider }]}>
    <Text style={{ color, fontWeight: "700" }}>{t(`reservationSales.email.status.${email.status}`)}</Text>
    <Text style={{ color: Colors.textSecondary }}>
      {email.recipient} · {new Date(email.createdAt).toLocaleString(i18n.language)}
    </Text>
    <Text style={{ color: Colors.textSecondary }}>{email.subject}</Text>
    {email.errorMessage ? <Text style={{ color: Colors.error }}>{email.errorMessage}</Text> : null}
  </View>;
}

export const salesStyles = StyleSheet.create({
  screen: { flex: 1 },
  content: { padding: 16, paddingBottom: 32, gap: 12, width: "100%", maxWidth: 760, alignSelf: "center" },
  title: { fontSize: 24, fontWeight: "700" },
  subtitle: { fontSize: 14, lineHeight: 20 },
  section: { borderWidth: 1, borderRadius: 16, padding: 14, gap: 10 },
  sectionTitle: { fontSize: 17, fontWeight: "700" },
  sectionBody: { gap: 9 },
  row: { flexDirection: "row", justifyContent: "space-between", gap: 12 },
  rowLabel: { flex: 1, fontSize: 14 },
  rowValue: { flex: 1, fontSize: 14, fontWeight: "600", textAlign: "right" },
  strong: { fontSize: 16, fontWeight: "800" },
  field: { gap: 5, flex: 1, minWidth: 140 },
  fieldLabel: { fontSize: 13, fontWeight: "700" },
  input: { minHeight: 44, borderWidth: 1, borderRadius: 10, paddingHorizontal: 10, fontSize: 15 },
  multiline: { minHeight: 80, textAlignVertical: "top", paddingTop: 10 },
  message: { borderWidth: 1, borderRadius: 12, padding: 11 },
  outline: { minHeight: 44, borderWidth: 1, borderRadius: 12, paddingHorizontal: 14, alignItems: "center", justifyContent: "center" },
  wrap: { flexDirection: "row", flexWrap: "wrap", gap: 8, alignItems: "center" },
  card: { borderWidth: 1, borderRadius: 14, padding: 13, gap: 6 },
  cardTitle: { fontSize: 16, fontWeight: "700" },
  emailRow: { borderTopWidth: StyleSheet.hairlineWidth, paddingTop: 8, gap: 3 },
});
