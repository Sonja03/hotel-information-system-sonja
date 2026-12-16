import { Redirect, Stack } from "expo-router";
import { useTranslation } from "react-i18next";
import { useTheme } from "@/src/providers/ThemeProvider";
import { useSession } from "@/src/providers/SessionProvider";

export default function HomeRootLayout() {
    const { t } = useTranslation();
    const { Colors } = useTheme();
    const { session, status } = useSession();

    if (status !== "authenticated" || session?.role !== "AGENT") {
        return <Redirect href="/" />;
    }

    return (
        <Stack screenOptions={{ 
            headerShown: true,
            contentStyle: { backgroundColor: Colors.screenBackground },
            headerShadowVisible: false,
            headerTintColor: Colors.textPrimary,
            headerStyle: {
                backgroundColor: Colors.tabBackground,
            },
        }} >
            <Stack.Screen name="apartments" options={{ title: t('dashboard.navigation.apartmentsTitle') }} />
            <Stack.Screen name="apartments/[id]" options={{ title: t('dashboard.navigation.apartmentsTitle') }} />
            <Stack.Screen name="reservations/[id]" options={{ title: t('reservationWorkflow.navigation.detailTitle') }} />
            <Stack.Screen name="reservations/[id]/guests" options={{ title: t('guestCheckIn.navigation.guests') }} />
            <Stack.Screen name="reservations/[id]/guest-form" options={{ title: t('guestCheckIn.navigation.guestForm') }} />
            <Stack.Screen name="reservations/[id]/guest-search" options={{ title: t('guestCheckIn.navigation.guestSearch') }} />
            <Stack.Screen name="reservations/[id]/check-in" options={{ title: t('guestCheckIn.navigation.checkIn') }} />
            <Stack.Screen name="reservations/[id]/payments" options={{ title: t('paymentWorkflow.navigation.title') }} />
            <Stack.Screen name="reservations/addReservation" options={{ title: t('reservationWorkflow.navigation.createTitle') }} />
            <Stack.Screen name="reservations/waitlist" options={{ title: t('reservationWorkflow.waitlist.title') }} />
            <Stack.Screen name="reservations/offers/index" options={{ title: t('reservationSales.offers.title') }} />
            <Stack.Screen name="reservations/offers/[offerId]" options={{ title: t('reservationSales.offers.detailTitle') }} />
            <Stack.Screen name="reservations/groups/index" options={{ title: t('reservationSales.groups.title') }} />
            <Stack.Screen name="reservations/groups/new" options={{ title: t('reservationSales.groups.newTitle') }} />
            <Stack.Screen name="reservations/groups/[groupId]" options={{ title: t('reservationSales.groups.detailTitle') }} />
            <Stack.Screen name="tasks" options={{ title: t('dashboard.navigation.tasksTitle') }} />
            <Stack.Screen name="tasks/create" options={{ title: t('taskWorkforce.agent.createTitle') }} />
            <Stack.Screen name="tasks/[id]" options={{ title: t('taskWorkforce.detail.title') }} />
            <Stack.Screen name="workforce" options={{ title: t('taskWorkforce.selfService.title') }} />
        </Stack>
    );
}
