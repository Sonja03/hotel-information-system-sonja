import { FilterChip } from "./ReservationWorkflowUi";
import { useTheme } from "@/src/providers/ThemeProvider";
import { BOOKING_SOURCES, BookingContact } from "@/src/types/types";
import { useTranslation } from "react-i18next";
import { ScrollView, StyleSheet, Text, View } from "react-native";
import { BookingField, BookingInput } from "./bookingFieldErrors";

type BookingTextField = Exclude<keyof BookingContact, "source">;

export function ReservationContactFields({ value, onChange, customRate }: {
  value: BookingContact;
  onChange: (value: BookingContact) => void;
  customRate: boolean;
}) {
  const { Colors } = useTheme();
  const { t } = useTranslation();

  function field(key: BookingTextField, label: string, maxLength: number, placeholder?: string) {
    return <ContactInput key={key} field={key} label={label} maxLength={maxLength} placeholder={placeholder}
      value={value[key] ?? ""} onChangeText={(text) => onChange({ ...value, [key]: text })} />;
  }

  return (
    <View style={styles.group}>
      <Text style={[styles.title, { color: Colors.textPrimary }]}>{t("reservationWorkflow.booking.contact")}</Text>
      <Text style={{ color: Colors.textSecondary }}>{t("reservationWorkflow.booking.source")}</Text>
      <ScrollView horizontal showsHorizontalScrollIndicator={false} style={styles.choiceScroll} contentContainerStyle={styles.choices}>
        {BOOKING_SOURCES.map((source) => (
          <FilterChip key={source} label={t(`reservationWorkflow.booking.sources.${source}`)}
            selected={value.source === source} onPress={() => onChange({ ...value, source })} />
        ))}
      </ScrollView>
      {field("holderName", t("reservationWorkflow.booking.holder"), 120)}
      {field("phone", t("reservationWorkflow.booking.phone"), 40)}
      {field("email", t("reservationWorkflow.booking.email"), 160)}
      {field("payerName", t("reservationWorkflow.booking.payer"), 120)}
      {field("externalReference", t("reservationWorkflow.booking.externalReference"), 80)}
      <View style={styles.times}>
        <View style={styles.timeCell}>{field("expectedArrival", t("reservationWorkflow.booking.expectedArrival"), 5, "14:00")}</View>
        <View style={styles.timeCell}>{field("expectedDeparture", t("reservationWorkflow.booking.expectedDeparture"), 5, "11:00")}</View>
      </View>
      {field("specialRequests", t("reservationWorkflow.booking.specialRequests"), 300)}
      {customRate && field("rateOverrideReason", t("reservationWorkflow.booking.rateOverrideReason"), 150)}
    </View>
  );
}

function ContactInput({ field, label, value, onChangeText, maxLength, placeholder }: {
  field: BookingTextField; label: string; value: string; onChangeText: (text: string) => void; maxLength: number; placeholder?: string;
}) {
  const { Colors } = useTheme();
  return (
    <View style={styles.field}>
      <Text style={{ color: Colors.textSecondary }}>{label}</Text>
      <BookingInput field={field as BookingField} value={value} onChangeText={onChangeText} accessibilityLabel={label}
        placeholder={placeholder} maxLength={maxLength}
        autoCapitalize={field === "email" ? "none" : "sentences"}
        keyboardType={field === "email" ? "email-address" : field === "phone" ? "phone-pad" : "default"}
        extraStyle={styles.input} />
    </View>
  );
}

const styles = StyleSheet.create({
  group: { gap: 10 },
  // No flex here: in a column a flex basis of 0 lets the error text overlap the next field.
  field: { gap: 4 },
  timeCell: { flex: 1 },
  title: { fontSize: 18, fontWeight: "700" },
  choices: { gap: 8, alignItems: "center" }, choiceScroll: { flexGrow: 0 },
  times: { flexDirection: "row", gap: 10 },
  input: { height: 46, borderWidth: 1, borderRadius: 12, paddingHorizontal: 12, fontSize: 15 },
});
