// REST 客户端：与 Spring Boot 后端 /api/outsourcing 一一对应。
// 移植源通过 @hatch/space-sdk 的 createActionClient 调用 actions；
// 开源移植版改为标准 fetch，调用真实 REST 接口并解包 common.ApiResponse。

export type ModelKey = "workbuddy" | "yuanbao" | "chatgpt" | "gemini" | "grok" | "xiaoyang";
export type TaskType =
  | "文案"
  | "脚本分镜"
  | "截图识别"
  | "资料初筛"
  | "本地整理"
  | "代码"
  | "视频生成"
  | "分析"
  | "其他";
export type Status = "进行中" | "已完成" | "失败" | "已弃用";

export interface OutsourcingRecord {
  id: number;
  occurredDate: string;
  occurredTime: string | null;
  model: ModelKey;
  taskType: TaskType;
  summary: string;
  source: string;
  status: Status;
  result: string;
  newSession: boolean | null;
  createdAt: string;
  updatedAt: string;
}

export interface RecordPayload {
  occurredDate: string;
  occurredTime: string | null;
  model: ModelKey;
  taskType: TaskType;
  summary: string;
  source: string;
  status: Status;
  result: string;
  newSession: boolean | null;
}

export interface ModelStat {
  model: ModelKey;
  today: number;
  week: number;
  total: number;
  running: number;
  done: number;
  settled: number;
  rate: number | null;
}

export interface TypeStat {
  taskType: TaskType;
  count: number;
}

export interface Overview {
  todayDate: string;
  weekStartDate: string;
  today: number;
  week: number;
  total: number;
  running: number;
  overallRate: number | null;
  models: ModelStat[];
  types: TypeStat[];
  recent: OutsourcingRecord[];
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
  /** listRecords: GET /api/outsourcing/records?limit=500 */
  listRecords: (limit = 500) =>
    request<{ records: OutsourcingRecord[] }>(`/api/outsourcing/records?limit=${limit}`),

  /** 总览统计（完成率口径见后端 Overview 说明） */
  getOverview: () => request<Overview>("/api/outsourcing/overview"),

  /** addRecord: POST /api/outsourcing/records */
  addRecord: (body: RecordPayload) =>
    request<OutsourcingRecord>("/api/outsourcing/records", {
      method: "POST",
      body: JSON.stringify(body),
    }),

  /** updateRecord: PUT /api/outsourcing/records/{id}（部分更新） */
  updateRecord: (args: { id: number } & Partial<RecordPayload>) => {
    const { id, ...rest } = args;
    return request<OutsourcingRecord>(`/api/outsourcing/records/${id}`, {
      method: "PUT",
      body: JSON.stringify(rest),
    });
  },

  /** deleteRecord: DELETE /api/outsourcing/records/{id} */
  deleteRecord: (args: { id: number }) =>
    request<{ deleted: boolean; id: number }>(`/api/outsourcing/records/${args.id}`, {
      method: "DELETE",
    }),

  /** 仅空表灌入演示数据，幂等 */
  seed: () =>
    request<{ seeded: number; total: number }>("/api/outsourcing/seed", {
      method: "POST",
      body: "{}",
    }),
};
