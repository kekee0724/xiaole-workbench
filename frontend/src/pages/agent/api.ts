// REST 客户端：与 Spring Boot 后端 /api/agent 一一对应。
// 开源移植版用标准 fetch 调用真实 REST 接口并解包 common.ApiResponse。

export type AgentMode = "graph" | "plain";

export interface AgentApplication {
  id: number;
  company: string;
  role: string;
  status: string;
  nextStep: string;
  createdAt: string;
  updatedAt: string;
}

export interface ApplicationPayload {
  company: string;
  role: string;
  status: string;
  nextStep: string;
}

export interface TraceStep {
  step: number;
  kind: "model" | "tool" | "final";
  title: string;
  detail: string;
}

export interface AgentRun {
  id: number;
  mode: AgentMode;
  question: string;
  matchedCompany: string | null;
  answer: string;
  toolCalls: number;
  trace: TraceStep[];
  createdAt: string;
}

export interface AskResult {
  run: AgentRun;
  answer: string;
  toolCalls: number;
  matchedCompany: string | null;
}

export interface ToolInfo {
  name: string;
  description: string;
  parameters: string;
}

export interface ModeInfo {
  mode: AgentMode;
  title: string;
  description: string;
}

export interface AgentOverview {
  applicationCount: number;
  runCount: number;
  graphRuns: number;
  plainRuns: number;
  totalToolCalls: number;
  matchedRuns: number;
  tools: ToolInfo[];
  modes: ModeInfo[];
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, {
    ...init,
    headers: {
      "Content-Type": "application/json",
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
  /** 总览统计 + 工具清单 + 两种模式对照说明 */
  getOverview: () => request<AgentOverview>("/api/agent/overview"),

  /** 投递列表 */
  listApplications: () =>
    request<{ applications: AgentApplication[] }>("/api/agent/applications"),

  /** 新增投递 */
  addApplication: (body: ApplicationPayload) =>
    request<AgentApplication>("/api/agent/applications", {
      method: "POST",
      body: JSON.stringify(body),
    }),

  /** 部分更新投递 */
  updateApplication: (args: { id: number } & Partial<ApplicationPayload>) => {
    const { id, ...rest } = args;
    return request<AgentApplication>(`/api/agent/applications/${id}`, {
      method: "PUT",
      body: JSON.stringify(rest),
    });
  },

  /** 删除投递 */
  deleteApplication: (id: number) =>
    request<{ deleted: boolean; id: number }>(`/api/agent/applications/${id}`, {
      method: "DELETE",
    }),

  /** 提问：离线脚本模型决策 + 工具查库，返回答复与 trace */
  ask: (question: string, mode: AgentMode) =>
    request<AskResult>("/api/agent/ask", {
      method: "POST",
      body: JSON.stringify({ question, mode }),
    }),

  /** 运行历史（倒序） */
  listRuns: (limit = 50) =>
    request<{ runs: AgentRun[] }>(`/api/agent/runs?limit=${limit}`),

  /** 删除运行记录 */
  deleteRun: (id: number) =>
    request<{ deleted: boolean; id: number }>(`/api/agent/runs/${id}`, {
      method: "DELETE",
    }),

  /** 仅空表灌入演示数据，幂等 */
  seed: () =>
    request<{ seeded: number; total: number }>("/api/agent/seed", {
      method: "POST",
      body: "{}",
    }),
};
