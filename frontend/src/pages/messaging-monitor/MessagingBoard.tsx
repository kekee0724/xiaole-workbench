import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Badge, Button, Card, Empty, Input, Segmented, Tag, message } from "antd";
import { MessageSquare, RefreshCw, Search, ShieldCheck, Trash2 } from "lucide-react";
import { api, type MessagingRole } from "./api";
import "./messaging.css";

function formatTime(iso: string | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString("zh-CN", { hour12: false });
}

function formatClock(iso: string | null): string {
  if (!iso) return "";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleTimeString("zh-CN", { hour12: false, hour: "2-digit", minute: "2-digit" });
}

/**
 * 微信看板（开源脱敏版）：只展示 SnapshotSource 抓取的快照。
 * 内置数据源为全虚构演示数据，不接真实微信；VIEWER 只读，ADMIN 可刷新/清理。
 */
export function MessagingBoard() {
  const queryClient = useQueryClient();
  const [role, setRole] = useState<MessagingRole>("VIEWER");
  const [query, setQuery] = useState("");
  const [selectedId, setSelectedId] = useState<number | null>(null);

  const statusQuery = useQuery({
    queryKey: ["messaging-status", role],
    queryFn: () => api.getStatus(role),
  });
  const status = statusQuery.data;

  const conversationsQuery = useQuery({
    queryKey: ["messaging-conversations", role, query],
    queryFn: () => api.listConversations(role, query.trim()),
  });
  const conversations = conversationsQuery.data?.conversations ?? [];

  // 默认选中第一个会话；列表变化后若选中项消失则回落到第一个。
  useEffect(() => {
    if (conversations.length === 0) {
      setSelectedId(null);
    } else if (selectedId === null || !conversations.some((c) => c.id === selectedId)) {
      setSelectedId(conversations[0].id);
    }
  }, [conversations, selectedId]);

  const detailQuery = useQuery({
    queryKey: ["messaging-conversation", role, selectedId],
    queryFn: () => api.getConversation(role, selectedId as number),
    enabled: selectedId !== null,
  });

  // 按后端配置的刷新间隔自动拉取最新快照状态（默认 60 秒），不触发抓取。
  const refreshIntervalSeconds = status?.refreshIntervalSeconds ?? 60;
  useEffect(() => {
    const timer = window.setInterval(() => {
      void queryClient.invalidateQueries({ queryKey: ["messaging-status"] });
      void queryClient.invalidateQueries({ queryKey: ["messaging-conversations"] });
    }, refreshIntervalSeconds * 1000);
    return () => window.clearInterval(timer);
  }, [queryClient, refreshIntervalSeconds]);

  const invalidateAll = async () => {
    await queryClient.invalidateQueries({ queryKey: ["messaging-status"] });
    await queryClient.invalidateQueries({ queryKey: ["messaging-conversations"] });
    await queryClient.invalidateQueries({ queryKey: ["messaging-conversation"] });
  };

  const refreshMutation = useMutation({
    mutationFn: () => api.refresh(role),
    onSuccess: async (result) => {
      message.success(
        `已刷新演示快照：${result.conversationCount} 个会话 / ${result.messageCount} 条消息` +
          (result.prunedSnapshots > 0 ? `，清理过期快照 ${result.prunedSnapshots} 帧` : ""),
      );
      await invalidateAll();
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "刷新失败"),
  });

  const cleanupMutation = useMutation({
    mutationFn: () => api.cleanup(role),
    onSuccess: async (result) => {
      message.success(
        result.deletedSnapshots > 0
          ? `已清理过期快照 ${result.deletedSnapshots} 帧（留存 ${result.retentionDays} 天）`
          : `没有过期快照（留存 ${result.retentionDays} 天）`,
      );
      await invalidateAll();
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "清理失败"),
  });

  const stats = [
    { label: "数据源", value: status ? (status.sourceOnline ? "在线" : "离线") : "—" },
    { label: "会话", value: status?.conversationCount ?? "—" },
    { label: "消息", value: status?.messageCount ?? "—" },
    { label: "未读", value: status?.unreadCount ?? "—" },
    { label: "快照帧数", value: status?.snapshotCount ?? "—" },
    { label: "留存策略", value: status ? `${status.retentionDays} 天` : "—" },
  ];

  return (
    <div className="messaging-board mx-auto w-full max-w-5xl px-3 py-5 sm:px-5">
      <div className="mb-4 flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="flex items-center gap-2 text-xl font-bold text-[var(--text)]">
            <MessageSquare size={20} /> 微信看板
          </h1>
          <p className="mt-1 max-w-2xl text-sm text-[var(--dim)]">
            开源脱敏版：只保留 SnapshotSource 数据源抽象，内置全虚构演示数据，
            不接真实微信、不抓取任何真实会话。真实数据源需自行实现 SnapshotSource
            并自行负责授权与合规。
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <Segmented
            value={role}
            onChange={(value) => setRole(value as MessagingRole)}
            options={[
              { label: "VIEWER 只读", value: "VIEWER" },
              { label: "ADMIN 管理", value: "ADMIN" },
            ]}
          />
          <Button
            icon={<RefreshCw size={14} />}
            disabled={role !== "ADMIN"}
            loading={refreshMutation.isPending}
            onClick={() => refreshMutation.mutate()}
          >
            刷新演示快照
          </Button>
          <Button
            icon={<Trash2 size={14} />}
            disabled={role !== "ADMIN"}
            loading={cleanupMutation.isPending}
            onClick={() => cleanupMutation.mutate()}
          >
            清理过期
          </Button>
        </div>
      </div>

      <div className="mb-4 grid grid-cols-3 gap-2 sm:grid-cols-6">
        {stats.map((s) => (
          <Card key={s.label} size="small" className="text-center">
            <div className="num text-lg font-bold text-[var(--text)]">{s.value}</div>
            <div className="text-xs text-[var(--dim)]">{s.label}</div>
          </Card>
        ))}
      </div>

      <Card size="small" className="mb-4">
        <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-[var(--dim)]">
          <span className="inline-flex items-center gap-1">
            <ShieldCheck size={14} />
            数据源：{status?.sourceName ?? "—"}
            {status ? (
              <Tag color={status.sourceOnline ? "green" : "red"} className="ml-1">
                {status.sourceOnline ? "在线" : "离线"}
              </Tag>
            ) : null}
          </span>
          <span>最近快照：{formatTime(status?.latestSnapshotAt ?? null)}</span>
          <span>
            每 <span className="num">{refreshIntervalSeconds}</span> 秒自动拉取状态 · 快照留存{" "}
            <span className="num">{status?.retentionDays ?? 7}</span> 天后清理
          </span>
          <span>当前角色：{role}{role === "VIEWER" ? "（刷新/清理需切到 ADMIN）" : ""}</span>
        </div>
      </Card>

      <div className="mb-3 max-w-md">
        <Input
          allowClear
          prefix={<Search size={14} />}
          placeholder="搜索会话名或消息内容，如：骑行"
          value={query}
          onChange={(event) => setQuery(event.target.value)}
        />
      </div>

      <div className="grid gap-3 md:grid-cols-[320px_1fr]">
        <div className="flex flex-col gap-2">
          {conversations.length === 0 ? (
            <Card>
              <Empty description={query ? "没有匹配的演示会话" : "暂无演示会话"} />
            </Card>
          ) : (
            conversations.map((conversation) => (
              <button
                key={conversation.id}
                type="button"
                className={`msg-conversation${conversation.id === selectedId ? " active" : ""}`}
                onClick={() => setSelectedId(conversation.id)}
              >
                <span className="flex items-center justify-between gap-2">
                  <span className="truncate text-sm font-medium">{conversation.title}</span>
                  <span className="flex shrink-0 items-center gap-2">
                    <span className="num text-xs text-[var(--dim)]">
                      {formatClock(conversation.lastMessageAt)}
                    </span>
                    <Badge count={conversation.unreadCount} size="small" />
                  </span>
                </span>
                <span className="mt-1 block truncate text-xs text-[var(--dim)]">
                  {conversation.lastMessagePreview}
                </span>
                <span className="num mt-1 block text-xs text-[var(--dim)]">
                  {conversation.messageCount} 条消息
                </span>
              </button>
            ))
          )}
        </div>

        <Card
          title={detailQuery.data?.conversation.title ?? "会话详情"}
          extra={
            detailQuery.data ? (
              <span className="num text-xs text-[var(--dim)]">
                {detailQuery.data.messages.length} 条消息
              </span>
            ) : null
          }
        >
          {detailQuery.data ? (
            <div className="flex flex-col gap-3">
              {detailQuery.data.messages.map((msg) =>
                msg.direction === "system" ? (
                  <div key={msg.id} className="text-center text-xs text-[var(--dim)]">
                    {msg.content}
                  </div>
                ) : (
                  <div
                    key={msg.id}
                    className={`flex flex-col ${msg.direction === "me" ? "items-end" : "items-start"}`}
                  >
                    <span className="mb-1 text-xs text-[var(--dim)]">
                      {msg.senderLabel} · {formatClock(msg.sentAt)}
                    </span>
                    <span className={`msg-bubble ${msg.direction}`}>{msg.content}</span>
                  </div>
                ),
              )}
            </div>
          ) : (
            <Empty description="选择左侧演示会话查看消息" />
          )}
        </Card>
      </div>

      <p className="mt-4 text-xs leading-relaxed text-[var(--dim)]">
        诚实边界：本页全部会话与消息均为虚构演示数据；后端只依赖 SnapshotSource 接口，
        不包含真实微信控制、截屏、自动化操作或会话抓取代码。角色头
        X-Workbench-Role 为演示鉴权口径，生产使用请替换为正式登录鉴权。
      </p>
    </div>
  );
}
