import { reservationWorkflowService } from "@/src/api/services/reservationWorkflowService";
import { FilterChip } from "@/src/components/screens/ReservationWorkflowScreen/ReservationWorkflowUi";
import { formatMoney, isStayPeriodValid } from "@/src/components/screens/ReservationWorkflowScreen/reservationWorkflowHelpers";
import { useBookingCatalog } from "@/src/hooks/useReservationWorkflows";
import { useTheme } from "@/src/providers/ThemeProvider";
import { AvailableApartment } from "@/src/types/types";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { ActivityIndicator, Pressable, Text, View } from "react-native";
import { SalesField, SalesMessage, salesStyles } from "./SalesUi";

export type GroupRoomSelection = {
  apartment: AvailableApartment;
  adults: string;
  children: string;
  ratePlanId?: number;
};

/** Lists rooms free for the whole group stay; each chosen room gets its own guests and tariff. */
export function GroupRoomPicker({ checkInDate, checkOutDate, excludedIds = [], selection, onChange }: {
  checkInDate: string; checkOutDate: string; excludedIds?: number[];
  selection: GroupRoomSelection[]; onChange: (next: GroupRoomSelection[]) => void;
}) {
  const { t } = useTranslation();
  const { Colors } = useTheme();
  const catalog = useBookingCatalog();
  const valid = isStayPeriodValid(checkInDate, checkOutDate);
  const available = useQuery({
    queryKey: ["reservation-groups", "availability", checkInDate, checkOutDate],
    queryFn: () => reservationWorkflowService.getAvailability({
      checkInDate, checkOutDate, guestCount: 1, page: 0, size: 100, sort: "name,asc",
    }),
    enabled: valid,
  });
  const defaultPlan = catalog.data?.ratePlans[0]?.ratePlanId;
  const toggle = (apartment: AvailableApartment) => {
    if (selection.some((item) => item.apartment.apartmentId === apartment.apartmentId)) {
      onChange(selection.filter((item) => item.apartment.apartmentId !== apartment.apartmentId));
    } else {
      onChange([...selection, { apartment, adults: String(Math.min(2, apartment.capacity)), children: "0", ratePlanId: defaultPlan }]);
    }
  };
  const patch = (apartmentId: number, change: Partial<GroupRoomSelection>) =>
    onChange(selection.map((item) => item.apartment.apartmentId === apartmentId ? { ...item, ...change } : item));

  if (!valid) {
    return <Text style={{ color: Colors.textSecondary }}>{t("reservationSales.groups.chooseDatesFirst")}</Text>;
  }
  if (available.isPending) {
    return <ActivityIndicator color={Colors.primary} />;
  }
  if (available.isError) {
    return <SalesMessage tone="error" text={t("reservationWorkflow.errors.availabilityDescription")} />;
  }
  const rooms = available.data.content.filter((room) => !excludedIds.includes(room.apartmentId));
  if (rooms.length === 0) {
    return <Text style={{ color: Colors.textSecondary }}>{t("reservationWorkflow.create.emptyAvailabilityTitle")}</Text>;
  }
  return <View style={{ gap: 9 }}>
    {rooms.map((room) => {
      const chosen = selection.find((item) => item.apartment.apartmentId === room.apartmentId);
      return <View key={room.apartmentId} style={[salesStyles.card, { borderColor: chosen ? Colors.primary : Colors.divider, backgroundColor: Colors.background }]}>
        <Pressable accessibilityRole="checkbox" accessibilityState={{ checked: Boolean(chosen) }} accessibilityLabel={room.name}
          onPress={() => toggle(room)}>
          <Text style={[salesStyles.cardTitle, { color: Colors.textPrimary }]}>{chosen ? "☑ " : "☐ "}{room.name}</Text>
          <Text style={{ color: Colors.textSecondary }}>
            {room.apartmentTypeName} · {room.capacity} {t("reservationWorkflow.common.guests")} · {formatMoney(room.defaultNightlyRate, t("reservationWorkflow.common.currency"))}
          </Text>
        </Pressable>
        {chosen ? <>
          <View style={salesStyles.wrap}>
            <SalesField label={t("reservationWorkflow.create.adults")} value={chosen.adults} keyboardType="number-pad" maxLength={2}
              onChangeText={(value) => patch(room.apartmentId, { adults: value.replace(/[^0-9]/g, "") })} />
            <SalesField label={t("reservationWorkflow.create.children")} value={chosen.children} keyboardType="number-pad" maxLength={2}
              onChangeText={(value) => patch(room.apartmentId, { children: value.replace(/[^0-9]/g, "") })} />
          </View>
          <View style={salesStyles.wrap}>
            {(catalog.data?.ratePlans ?? []).map((plan) => <FilterChip key={plan.ratePlanId} label={plan.name}
              selected={chosen.ratePlanId === plan.ratePlanId} onPress={() => patch(room.apartmentId, { ratePlanId: plan.ratePlanId })} />)}
          </View>
        </> : null}
      </View>;
    })}
  </View>;
}

/** Validates a room choice against its capacity; returns the request or null. */
export function toGroupRoomRequest(item: GroupRoomSelection) {
  const adults = Number(item.adults);
  const children = Number(item.children || "0");
  if (!Number.isInteger(adults) || adults < 1 || !Number.isInteger(children) || children < 0
    || adults + children > item.apartment.capacity || !item.ratePlanId) {
    return null;
  }
  return { apartmentId: item.apartment.apartmentId, adultCount: adults, childCount: children, ratePlanId: item.ratePlanId };
}
