import { Alert, Platform } from "react-native";

type AlertButtons = Parameters<typeof Alert.alert>[2];

/**
 * Shows a confirmation on every platform. React Native Web's Alert does not
 * render, so the web build uses the browser confirm dialog instead.
 */
export function confirmAction(title: string, message: string, buttons: AlertButtons) {
  if (Platform.OS === "web") {
    if (window.confirm(`${title}\n\n${message}`)) {
      buttons?.find((button) => button.style !== "cancel" && button.onPress)?.onPress?.();
    }
    return;
  }
  Alert.alert(title, message, buttons);
}
