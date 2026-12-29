// REST 客户端：与 Spring Boot /api/ruleflow 一一对应，统一解包 common.ApiResponse。
export interface ConditionSpec {
  field: string;
  operator: string;
  value?: unknown;
}
export interface ConditionGroup {
  combinator: "AND" | "OR";
  conditions: ConditionSpec[];
}
export interface ActionSpec {
  type: "TAG" | "ROUTE" | "INTERCEPT" | "BONUS";
  key?: string;
  value?: unknown;
  label?: string;
}
export interface RuleVersion {
  id: number;
  definitionId: number;
  versionNo: number;
  status: "DRAFT" | "ACTIVE" | "ARCHIVED";
  conditionsJson: string;
  actionsJson: string;
  priority: number;
  conflictStrategy: string;
  changeNote: string;
  publishedAt: string | null;
  createdAt: string;
}
export interface RuleItem {
  id: number;
  code: string;
  name: string;
  category: string;
  description: string;
  enabled: boolean;
  conflictStrategy: string;
  activeVersion: number;
  versions: RuleVersion[];
  createdAt: string;
  updatedAt: string;
}
export interface ConditionExplanation {
  field: string;
  operator: string;
  expected: unknown;
  actual: unknown;
  passed: boolean;
  note: string;
}
export interface RuleOutcome {
  ruleCode: string;
  ruleName: string;
  versionNo: number;
  matched: boolean;
  conflictStrategy: string;
  reason: string;
  explanations: ConditionExplanation[];
  actions: ActionSpec[];
}
export interface LogItem {
  id: number;
  ruleCode: string;
  versionNo: number;
  ruleName: string;
  matched: boolean;
  conflictStrategy: string;
  input: Record<string, unknown>;
  explanations: ConditionExplanation[];
  actions: ActionSpec[];
  reason: string;
  businessType: string;
  businessId: string;
  createdAt: string;
}
export interface EvaluateResult {
  businessType: string;
  businessId: string;
  fields: Record<string, unknown>;
  strategy: string;
  outcomes: RuleOutcome[];
  actions: ActionSpec[];
  decision: {
    intercepted: boolean;
    interceptReason: string;
    tags: string[];
    routes: Record<string, unknown>;
    bonusScore: number;
  };
  logIds: number[];
}
export interface NodeSpec {
  key: string;
  name: string;
  type: "START" | "APPROVAL" | "END";
  assignee: string;
  assignees?: string[];
  approveMode: string;
  conditionJson?: string | null;
  timeoutMinutes?: number | null;
  onReject?: string | null;
}
export interface WorkflowDef {
  id: number;
  code: string;
  name: string;
  description: string;
  version: number;
  enabled: boolean;
  nodes: NodeSpec[];
}
export interface InstanceItem {
  id: number;
  definitionCode: string;
  businessType: string;
  businessId: string;
  title: string;
  status: "RUNNING" | "APPROVED" | "REJECTED" | "CANCELLED";
  currentNodeKey: string;
  variables: Record<string, unknown>;
  version: number;
  startedBy: string;
  createdAt: string;
  updatedAt: string;
}
export interface TaskItem {
  id: number;
  instanceId: number;
  nodeKey: string;
  nodeName: string;
  assignee: string;
  status: "PENDING" | "APPROVED" | "REJECTED" | "TRANSFERRED" | "CANCELLED";
  approveMode: string;
  action: string;
  comment: string;
  idempotencyKey: string;
  reminderCount: number;
  lastRemindedAt: string | null;
  dueAt: string | null;
  version: number;
  createdAt: string;
  updatedAt: string;
}
export interface HistoryItem {
  id: number;
  instanceId: number;
  taskId: number;
  actor: string;
  action: string;
  comment: string;
  idempotencyKey: string;
  detail: Record<string, unknown>;
  createdAt: string;
}
export interface EventItem {
  id: number;
  eventType: string;
  sourceModule: string;
  businessType: string;
  businessId: string;
  payload: Record<string, unknown>;
  status: string;
  resultNote: string;
  createdAt: string;
}
export interface InstanceDetail {
  instance: InstanceItem;
  tasks: TaskItem[];
  history: HistoryItem[];
  events: EventItem[];
}
export interface OverviewResult {
  ruleCount: number;
  activeVersionCount: number;
  logCount: number;
  workflowDefinitionCount: number;
  instanceCount: number;
  pendingTaskCount: number;
  overdueTaskCount: number;
  eventCount: number;
  rules: RuleItem[];
  workflows: WorkflowDef[];
  integrationHighlights: EventItem[];
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, {
    ...init,
    headers: { "Content-Type": "application/json", ...(init?.headers ?? {}) },
  });
  const envelope = (await res.json().catch(() => ({}))) as {
    ok?: boolean;
    message?: string;
    data?: T;
  };
  if (!res.ok || envelope.ok === false) {
    throw new Error(envelope.message || `请求失败（HTTP ${res.status}）`);
  }
  return envelope.data as T;
}

export const api = {
  overview: () => request<OverviewResult>("/api/ruleflow/overview"),
  rules: () => request<RuleItem[]>("/api/ruleflow/rules"),
  logs: (params?: { ruleCode?: string; limit?: number }) => {
    const qs = new URLSearchParams();
    if (params?.ruleCode) qs.set("ruleCode", params.ruleCode);
    if (params?.limit) qs.set("limit", String(params.limit));
    return request<LogItem[]>(`/api/ruleflow/logs${qs.toString() ? `?${qs}` : ""}`);
  },
  evaluate: (body: { ruleCode?: string; businessType?: string; businessId?: string; fields: Record<string, unknown> }) =>
    request<EvaluateResult>("/api/ruleflow/rules/evaluate", {
      method: "POST",
      body: JSON.stringify(body),
    }),
  workflows: () => request<WorkflowDef[]>("/api/ruleflow/workflows"),
  instances: (status?: string) =>
    request<InstanceItem[]>(`/api/ruleflow/instances${status ? `?status=${status}` : ""}`),
  instanceDetail: (id: number) => request<InstanceDetail>(`/api/ruleflow/instances/${id}`),
  tasks: (params?: { status?: string; assignee?: string }) => {
    const qs = new URLSearchParams();
    if (params?.status) qs.set("status", params.status);
    if (params?.assignee) qs.set("assignee", params.assignee);
    return request<TaskItem[]>(`/api/ruleflow/tasks${qs.toString() ? `?${qs}` : ""}`);
  },
  act: (id: number, action: "approve" | "reject" | "transfer" | "remind", body: Record<string, unknown>) =>
    request<unknown>(`/api/ruleflow/tasks/${id}/${action}`, {
      method: "POST",
      body: JSON.stringify(body),
    }),
  scanTimeouts: () => request<{ remindedTasks: number; message: string }>("/api/ruleflow/instances/scan-timeouts", { method: "POST" }),
  events: (limit = 30) => request<EventItem[]>(`/api/ruleflow/integrations/events?limit=${limit}`),
};
