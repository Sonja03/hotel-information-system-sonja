import { useAuth } from "@/src/hooks/useAuth";
import { useAvailableTasks, useMyTasks, useTaskDetail, useCompleteChecklistItem } from "@/src/hooks/useTaskWorkflows";
import { useTheme } from "@/src/providers/ThemeProvider";
import { OperationalTask } from "@/src/types/types";
import { getUserFacingErrorMessage } from "@/src/util/apiError";
import { parsePositiveId } from "@/src/util/idParams";
import { useLocalSearchParams } from "expo-router";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { RefreshControl, ScrollView, StyleSheet, Text, View } from "react-native";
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
              done.mutate(task.taskId, {
                onError: (failure) => setError(getUserFacingErrorMessage(failure, t("taskWorkforce.checklist.error"))),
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
    {task.data && <ChecklistCard task={task.data} loading={done.isPending} onComplete={() => {
      setError("");
      done.mutate(task.data.taskId, {
        onError: (failure) => setError(getUserFacingErrorMessage(failure, t("taskWorkforce.checklist.error"))),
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
        <Text style={[styles.taskTitle, { color: Colors.textPrimary }]}>{task.title}</Text>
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
  taskTitle: { flex: 1, fontSize: 16, fontWeight: "700" },
});
