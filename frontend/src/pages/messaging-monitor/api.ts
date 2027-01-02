// REST 客户端：与 Spring Boot 后端 /api/messaging 一一对应。
// 开源脱敏版只接虚构演示数据源（SnapshotSource 抽象），不接真实微信。
// 鉴权为演示口径：请求头 X-Workbench-Role: VIEWER|ADMIN。

export type MessagingRole = "VIEWER" | "ADMIN";

export interface MessagingStatus {
  sourceName: string;
  sourceOnline: boolean;
  latestSnapshotAt: string | null;
  snapshotCount: number;
  conversationCount: number;
  messageCount: number;
  unreadCount: number;
  retentionDays: number;
  refreshIntervalSeconds: number;
  role: MessagingRole;
}

export interface MessagingConversation {
  id: number;
  externalKey: string;
  title: string;
  unreadCount: number;
  lastMessagePreview: string;
  lastMessageAt: string | null;
  messageCount: number;
}

export interface MessagingMessage {
  id: number;
  direction: "me" | "them" | "system";
  senderLabel: string;
  content: string;
  sentAt: string;
}

export interface ConversationDetail {
  conversation: MessagingConversation;
  messages: MessagingMessage[];
}

export interface RefreshResult {
  snapshotId: number;
  capturedAt: string;
  conversationCount: number;
  messageCount: number;
  prunedSnapshots: number;
}

export interface CleanupResult {
  deletedSnapshots: number;
  retentionDays: number;
  cutoff: string;
}

async function request<T>(path: string, role: MessagingRole, init?: RequestInit): Promise<T> {
  const res = await fetch(path, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      "X-Workbench-Role": role,
      ...(init?.headers ?? {}),
    },
  });
  const body = (await res.json().catch(() => null)) as
    | { ok?: boolean; message?: string; data?: T }
    | null;
  if (!res.ok || body?.ok === false) {
    throw new Error(body?.message || `请求失败（HTTP ${res.status}）`);
  }
  return body?.data as T;
}

export const api = {
  getStatus: (role: MessagingRole) => request<MessagingStatus>("/api/messaging/status", role),

  listConversations: (role: MessagingRole, query: string) =>
    request<{ snapshotAt: string | null; conversations: MessagingConversation[] }>(
      `/api/messaging/conversations${query ? `?query=${encodeURIComponent(query)}` : ""}`,
      role,
    ),

  getConversation: (role: MessagingRole, id: number) =>
    request<ConversationDetail>(`/api/messaging/conversations/${id}`, role),

  refresh: (role: MessagingRole) =>
    request<RefreshResult>("/api/messaging/refresh", role, {
      method: "POST",
      body: "{}",
    }),

  cleanup: (role: MessagingRole) =>
    request<CleanupResult>("/api/messaging/cleanup", role, {
      method: "POST",
      body: "{}",
    }),
};
