import { useAuth } from "@/src/hooks/useAuth";
import { useAvailableTasks, useMyTasks, useTaskDetail, useCompleteChecklistItem } from "@/src/hooks/useTaskWorkflows";
import { useTheme } from "@/src/providers/ThemeProvider";
import { OperationalTask } from "@/src/types/types";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { parsePositiveId } from "@/src/util/idParams";
import { useLocalSearchParams } from "expo-router";
import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Pressable, RefreshControl, ScrollView, StyleSheet, Text, View } from "react-native";
import { Icon } from "@/src/components/atoms/Icon/Icon";
import { SafeAreaView } from "react-native-safe-area-context";
import { LoadMore, TaskStatusBadge, WorkflowButton, WorkflowCard, WorkflowState } from "./TaskWorkflowUi";

const listFilters = { size: 20, sort: "updatedAt,desc" } as const;

export default function WorkerDashboardScreen() {
  const { Colors } = useTheme();
  const { t } = useTranslation();
  const { logout, isLoggingOut } = useAuth();
  const available = useAvailableTasks(listFilters);
  const mine = useMyTasks(listFilters);
  const done = useCompleteChecklistItem();
  const [error, setError] = useState("");
  const [confirmation, setConfirmation] = useState("");
  useEffect(() => {
    if (!confirmation) return;
    const timer = setTimeout(() => setConfirmation(""), 8000);
    return () => clearTimeout(timer);
  }, [confirmation]);
  const refresh = () => void Promise.all([available.refetch(), mine.refetch()]);
  const myOpen = mine.tasks.filter((task) => task.status !== "COMPLETED" && task.status !== "CANCELLED");
  const open = [...myOpen, ...available.tasks];
  const completed = mine.tasks.filter((task) => task.status === "COMPLETED");

  return (
    <SafeAreaView edges={["bottom"]} style={[styles.screen, { backgroundColor: Colors.screenBackground }]}>
      <ScrollView contentContainerStyle={styles.content}
        refreshControl={<RefreshControl refreshing={available.isRefetching || mine.isRefetching} onRefresh={refresh} />}>
        <View style={styles.header}>
          <Text style={[styles.title, { color: Colors.textPrimary }]}>{t("taskWorkforce.checklist.title")}</Text>
          <WorkflowButton label={t("session.logout")} onPress={() => void logout()} loading={isLoggingOut} variant="secondary" />
        </View>
        {error ? <Text accessibilityRole="alert" style={{ color: Colors.error }}>{error}</Text> : null}
        {confirmation ? (
          <View accessibilityRole="alert" accessibilityLiveRegion="polite"
            style={[styles.success, { borderColor: Colors.success, backgroundColor: Colors.background }]}>
            <Icon name="CircleCheck" size={22} color={Colors.success} />
            <Text style={[styles.successText, { color: Colors.textPrimary }]}>{confirmation}</Text>
            <Pressable accessibilityRole="button" accessibilityLabel={t("taskWorkforce.checklist.dismiss")}
              onPress={() => setConfirmation("")} hitSlop={10}>
              <Icon name="X" size={18} color={Colors.textSecondary} />
            </Pressable>
          </View>
        ) : null}
        {open.length > 0 && <Text style={[styles.title, { color: Colors.textPrimary }]}>{t("taskWorkforce.checklist.open", { count: open.length })}</Text>}
        {(available.isError || mine.isError) && <WorkflowState icon="CircleAlert"
          title={t("taskWorkforce.common.errorTitle")} description={t("taskWorkforce.worker.availableError")}
          actionLabel={t("taskWorkforce.common.retry")} onAction={refresh} />}
        {open.length === 0 && !available.isError && !mine.isError && !available.isPending && !mine.isPending &&
          <WorkflowState icon="ClipboardList" title={t("taskWorkforce.checklist.empty")}
            description={t("taskWorkforce.worker.availableEmptyDescription")} />}
        {(available.isPending || mine.isPending) && <Text style={{ color: Colors.textSecondary }}>{t("taskWorkforce.common.loading")}</Text>}
        {open.map((task) => (
          <ChecklistCard key={task.taskId} task={task} disabled={done.isPending}
            loading={done.isPending && done.variables === task.taskId}
            onComplete={() => {
              setError("");
              setConfirmation("");
              done.mutate(task.taskId, {
                onSuccess: () => setConfirmation(task.apartmentName
                  ? t("taskWorkforce.checklist.doneRoom", { name: task.apartmentName })
                  : t("taskWorkforce.checklist.doneTask", { title: task.title })),
                onError: (failure) => setError(checklistError(failure, t)),
              });
            }} />
        ))}
        <LoadMore visible={Boolean(available.hasNextPage)} loading={available.isFetchingNextPage}
          onPress={() => void available.fetchNextPage()} />
        {completed.length > 0 && <Text style={[styles.title, { color: Colors.textPrimary }]}>{t("taskWorkforce.checklist.completed")}</Text>}
        {completed.map((task) => <ChecklistCard key={task.taskId} task={task} />)}
        <LoadMore visible={Boolean(mine.hasNextPage)} loading={mine.isFetchingNextPage}
          onPress={() => void mine.fetchNextPage()} />
      </ScrollView>
    </SafeAreaView>
  );
}

export function WorkerChecklistDetail() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const task = useTaskDetail(parsePositiveId(id));
  const done = useCompleteChecklistItem();
  const { t } = useTranslation();
  const { Colors } = useTheme();
  const [error, setError] = useState("");

  return <View style={styles.content}>
    {task.isPending && <Text style={{ color: Colors.textSecondary }}>{t("taskWorkforce.common.loading")}</Text>}
    {task.isError && <Text style={{ color: Colors.error }}>{t("taskWorkforce.worker.availableError")}</Text>}
    {error ? <Text accessibilityRole="alert" style={{ color: Colors.error }}>{error}</Text> : null}
    {done.isSuccess ? <Text accessibilityRole="alert" accessibilityLiveRegion="polite" style={[styles.successText, { color: Colors.success }]}>
      {task.data?.apartmentName ? t("taskWorkforce.checklist.doneRoom", { name: task.data.apartmentName })
        : t("taskWorkforce.checklist.doneTask", { title: task.data?.title ?? "" })}
    </Text> : null}
    {task.data && <ChecklistCard task={task.data} loading={done.isPending} onComplete={() => {
      setError("");
      done.mutate(task.data.taskId, {
        onError: (failure) => setError(checklistError(failure, t)),
      });
    }} />}
  </View>;
}

function ChecklistCard({ task, onComplete, loading, disabled }: {
  task: OperationalTask;
  onComplete?: () => void;
  loading?: boolean;
  disabled?: boolean;
}) {
  const { Colors } = useTheme();
  const { t } = useTranslation();
  const canFinish = onComplete && task.status !== "COMPLETED" && task.status !== "CANCELLED";
  return (
    <WorkflowCard>
      <View style={styles.header}>
        <View style={styles.cardTitle}>
          <Text accessibilityRole="header" style={[styles.room, { color: Colors.textPrimary }]}>
            {task.apartmentName ? t("taskWorkforce.checklist.room", { name: task.apartmentName }) : t("taskWorkforce.checklist.noRoom")}
          </Text>
          <Text style={[styles.taskTitle, { color: Colors.textSecondary }]}>{task.title}</Text>
        </View>
        <TaskStatusBadge status={task.status} />
      </View>
      {task.description ? <Text style={{ color: Colors.textSecondary }}>{task.description}</Text> : null}
      {canFinish && <WorkflowButton label={t("taskWorkforce.checklist.finish")}
        onPress={onComplete} loading={loading} disabled={disabled} />}
    </WorkflowCard>
  );
}

const styles = StyleSheet.create({
  screen: { flex: 1 },
  content: { padding: 16, paddingBottom: 32, gap: 12 },
  header: { flexDirection: "row", justifyContent: "space-between", alignItems: "center", gap: 10 },
  title: { flex: 1, fontSize: 20, fontWeight: "700" },
  cardTitle: { flex: 1, gap: 2 },
  room: { fontSize: 22, fontWeight: "800" },
  taskTitle: { fontSize: 15, fontWeight: "600" },
  success: { flexDirection: "row", alignItems: "center", gap: 10, borderWidth: 1.5, borderRadius: 12, padding: 12 },
  successText: { flex: 1, fontSize: 15, fontWeight: "600", lineHeight: 21 },
});

/** Explains the one rule cleaning staff can run into in their own language. */
function checklistError(failure: unknown, t: (key: string) => string) {
  const message = getUserFacingErrorMessage(failure, t("taskWorkforce.checklist.error"));
  return /awaiting cleaning/i.test(message) ? t("taskWorkforce.checklist.notDirty") : message;
}
