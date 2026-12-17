import { createContext, useCallback, useContext, useMemo, useRef, useState, type ComponentProps, type ReactNode, type RefObject } from "react";
import { Platform, ScrollView, StyleSheet, Text, TextInput, View, type StyleProp, type TextStyle } from "react-native";
import { useTheme } from "@/src/providers/ThemeProvider";

/** A quantity field belongs to one extra service, so its error and focus never spill over to another. */
export type QuantityField = `quantity:${number}`;
export const quantityField = (extraServiceId: number): QuantityField => `quantity:${extraServiceId}`;

/** Booking fields that can carry their own error message on the confirmation step. */
export type BookingField =
  | QuantityField | "nightlyRate" | "promotionCode" | "voucherCode" | "deposit" | "note"
  | "holderName" | "phone" | "email" | "externalReference" | "expectedArrival" | "expectedDeparture"
  | "rateOverrideReason";

/** Order of the fields on screen after the quantities, which come first. */
const FIELD_ORDER: BookingField[] = [
  "nightlyRate", "promotionCode", "voucherCode", "deposit", "note",
  "holderName", "phone", "email", "externalReference", "expectedArrival", "expectedDeparture", "rateOverrideReason",
];

/** The field the user reaches first on screen; quantities keep the order of the selected services. */
export function firstOnScreen(fields: BookingField[], extraServiceIds: number[]): BookingField | undefined {
  const rank = (field: BookingField) => field.startsWith("quantity:")
    ? extraServiceIds.indexOf(Number(field.slice("quantity:".length))) - extraServiceIds.length
    : FIELD_ORDER.indexOf(field);
  return [...fields].sort((a, b) => rank(a) - rank(b))[0];
}

/** Server field paths (Bean Validation) mapped to the field the user can fix. */
const SERVER_FIELDS: Record<string, BookingField> = {
  nightlyRate: "nightlyRate", promotionCode: "promotionCode", voucherCode: "voucherCode",
  depositRequired: "deposit", depositDueAt: "deposit", note: "note",
  "contact.holderName": "holderName", "contact.phone": "phone", "contact.email": "email",
  "contact.externalReference": "externalReference", "contact.expectedArrival": "expectedArrival",
  "contact.expectedDeparture": "expectedDeparture", "contact.rateOverrideReason": "rateOverrideReason",
};

/** @param extraServiceIds the selected services in the order they were sent, to resolve `extraServices[i]` */
export function serverField(path: string | undefined, extraServiceIds: number[] = []): BookingField | undefined {
  if (!path) return undefined;
  const extra = /^(?:request\.)?extraServices\[(\d+)\]/.exec(path);
  if (extra) {
    const id = extraServiceIds[Number(extra[1])];
    return id === undefined ? undefined : quantityField(id);
  }
  return SERVER_FIELDS[path] ?? SERVER_FIELDS[path.replace(/^request\./, "")];
}

interface FieldErrorsContext {
  errors: Partial<Record<BookingField, string>>;
  register: (field: BookingField) => (input: TextInput | null) => void;
  clear: (field: BookingField) => void;
}

const Context = createContext<FieldErrorsContext>({ errors: {}, register: () => () => undefined, clear: () => undefined });

export function useBookingFieldErrors(scrollRef: RefObject<ScrollView | null>, contentRef: RefObject<View | null>,
  onCleared?: (field: BookingField) => void) {
  const [errors, setErrors] = useState<Partial<Record<BookingField, string>>>({});
  const inputs = useRef<Partial<Record<BookingField, TextInput | null>>>({});

  const register = useCallback((field: BookingField) => (input: TextInput | null) => {
    inputs.current[field] = input;
  }, []);
  const errorsRef = useRef(errors);
  errorsRef.current = errors;
  const clear = useCallback((field: BookingField) => {
    if (!errorsRef.current[field]) return;
    setErrors((current) => ({ ...current, [field]: undefined }));
    onCleared?.(field);
  }, [onCleared]);

  /** Shows the message under the field, scrolls it into view and moves the focus to it. */
  const show = useCallback((field: BookingField, message: string) => {
    setErrors({ [field]: message });
    setTimeout(() => {
      const input = inputs.current[field];
      if (!input) return;
      if (Platform.OS === "web") {
        const element = input as unknown as HTMLElement;
        element.scrollIntoView?.({ block: "center", behavior: "smooth" });
        element.focus?.({ preventScroll: true });
        return;
      }
      const content = contentRef.current;
      if (content) {
        input.measureLayout(content, (_x, y) => scrollRef.current?.scrollTo({ y: Math.max(0, y - 96), animated: true }), () => undefined);
      }
      input.focus();
    }, 50);
  }, [contentRef, scrollRef]);

  const reset = useCallback(() => setErrors({}), []);
  const value = useMemo(() => ({ errors, register, clear }), [errors, register, clear]);
  return { value, show, reset, errors };
}

export function BookingFieldErrorsProvider({ value, children }: { value: FieldErrorsContext; children: ReactNode }) {
  return <Context.Provider value={value}>{children}</Context.Provider>;
}

export function useBookingField(field: BookingField) {
  const { errors, register, clear } = useContext(Context);
  return { error: errors[field], ref: register(field), clear: () => clear(field) };
}

export function FieldError({ message }: { message?: string }) {
  const { Colors } = useTheme();
  if (!message) return null;
  return <Text accessibilityRole="alert" accessibilityLiveRegion="assertive" style={{ color: Colors.error, fontSize: 13, fontWeight: "600" }}>{message}</Text>;
}

/** Text input for the confirmation step that shows its own error and can be focused when invalid. */
export function BookingInput({ field, extraStyle, onChangeText, ...props }: ComponentProps<typeof TextInput> & {
  field: BookingField; extraStyle?: StyleProp<TextStyle>;
}) {
  const { Colors } = useTheme();
  const { error, ref, clear } = useBookingField(field);
  return <>
    <TextInput ref={ref} {...props} placeholderTextColor={Colors.tertiary}
      aria-invalid={error ? true : undefined}
      onChangeText={(value) => { clear(); onChangeText?.(value); }}
      style={[styles.input, extraStyle, { color: Colors.textPrimary, borderColor: error ? Colors.error : Colors.divider, borderWidth: error ? 2 : 1, backgroundColor: Colors.background }]} />
    <FieldError message={error} />
  </>;
}

const styles = StyleSheet.create({
  input: { minHeight: 46, borderWidth: 1, borderRadius: 12, paddingHorizontal: 12, fontSize: 15 },
});
