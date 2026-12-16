import { useTheme } from "@/src/providers/ThemeProvider";
import { parseDateKeyToLocalNoon, toDateKey } from "@/src/util/dateKey";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Modal, StyleSheet, Text, View } from "react-native";
import type { DateTimePickerProps } from "./DateTimePicker";

function inputValue(date: Date, withTime: boolean) {
  const day = toDateKey(date);
  if (!withTime) return day;
  return `${day}T${String(date.getHours()).padStart(2, "0")}:${String(date.getMinutes()).padStart(2, "0")}`;
}

function PickerForm({ initialValue, timePicker = true, minimumDate, maximumDate, onClose, onConfirm }: DateTimePickerProps) {
  const { t } = useTranslation();
  const { Colors } = useTheme();
  const initial = initialValue ?? minimumDate ?? maximumDate ?? new Date();
  const [value, setValue] = useState(() => inputValue(initial, timePicker));
  const title = t(timePicker ? "datePicker.titleDateTime" : "datePicker.titleDateOnly");
  return (
    <View style={styles.overlay}>
      <View style={[styles.dialog, { backgroundColor: Colors.background }]}>
        <Text accessibilityRole="header" style={[styles.title, { color: Colors.textPrimary }]}>{title}</Text>
        <form onSubmit={(event) => {
          event.preventDefault();
          const date = timePicker ? new Date(value) : parseDateKeyToLocalNoon(value);
          if (!date || !Number.isFinite(date.getTime())) return;
          onConfirm(date);
          onClose();
        }} style={{ display: "grid", gap: 12 }}>
          <input autoFocus required aria-label={title} type={timePicker ? "datetime-local" : "date"}
            min={minimumDate && inputValue(minimumDate, timePicker)}
            max={maximumDate && inputValue(maximumDate, timePicker)}
            value={value} onChange={(event) => setValue(event.currentTarget.value)}
            style={{ padding: 10, borderRadius: 8, border: `1px solid ${Colors.divider}`, boxSizing: "border-box",
              color: Colors.textPrimary, background: Colors.screenBackground, font: "inherit" }} />
          <div style={{ display: "flex", justifyContent: "flex-end", gap: 8 }}>
            <button type="button" onClick={onClose}>{t("datePicker.common.cancel")}</button>
            <button type="submit">{t("datePicker.common.confirm")}</button>
          </div>
        </form>
      </View>
    </View>
  );
}

export default function DateTimePicker(props: DateTimePickerProps) {
  return (
    <Modal visible={props.visible} transparent onRequestClose={props.onClose}>
      {props.visible && <PickerForm {...props} />}
    </Modal>
  );
}

const styles = StyleSheet.create({
  overlay: { flex: 1, alignItems: "center", justifyContent: "center", backgroundColor: "rgba(0,0,0,0.45)", padding: 16 },
  dialog: { width: "100%", maxWidth: 360, padding: 20, borderRadius: 14, gap: 12 },
  title: { fontSize: 18, fontWeight: "700" },
});
