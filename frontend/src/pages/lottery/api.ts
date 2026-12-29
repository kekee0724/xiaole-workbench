// REST 客户端：与 Spring Boot 后端 /api/lotteries 一一对应。
// 移植源通过 @hatch/space-sdk 的 createActionClient 调用 actions；
// 开源移植版改为标准 fetch，调用真实 REST 接口。

export type Platform = "x" | "weibo" | "other";
export type Status = "todo" | "entered" | "won" | "lost" | "skipped";

export interface Item {
  id: number;
  platform: Platform;
  organizer: string;
  title: string;
  prize: string;
  prizeValue: number | null;
  url: string;
  requirements: string;
  status: Status;
  starred: boolean;
  drawAt: string | null;
  deadlineAt: string | null;
  enteredAt: string | null;
  resultNote: string;
  notes: string;
  createdAt: string;
  updatedAt: string;
}

export interface LotteryFieldsPayload {
  platform: Platform;
  organizer: string;
  title: string;
  prize: string;
  prizeValue: number | null;
  url: string;
  requirements: string;
  status: Status;
  starred: boolean;
  drawAt: string | null;
  deadlineAt: string | null;
  resultNote: string;
  notes: string;
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, {
    ...init,
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {}),
    },
  });
  if (!res.ok) {
    let message = `请求失败（HTTP ${res.status}）`;
    try {
      const body = (await res.json()) as { message?: string };
      if (body?.message) message = body.message;
    } catch {
      // 非 JSON 错误响应，保留 HTTP 状态提示
    }
    throw new Error(message);
  }
  return (await res.json()) as T;
}

export const api = {
  /** listLotteries: GET /api/lotteries */
  listLotteries: (_args?: Record<string, never>) =>
    request<{ items: Item[] }>("/api/lotteries"),

  /** addLottery: POST /api/lotteries */
  addLottery: (body: LotteryFieldsPayload) =>
    request<{ item: Item }>("/api/lotteries", {
      method: "POST",
      body: JSON.stringify(body),
    }),

  /** updateLottery: PUT /api/lotteries/{id} */
  updateLottery: (args: { id: number } & LotteryFieldsPayload) =>
    request<{ item: Item }>(`/api/lotteries/${args.id}`, {
      method: "PUT",
      body: JSON.stringify(args),
    }),

  /** setStatus: PATCH /api/lotteries/{id}/status */
  setStatus: (args: { id: number; status: Status; resultNote?: string }) =>
    request<{ item: Item }>(`/api/lotteries/${args.id}/status`, {
      method: "PATCH",
      body: JSON.stringify({ status: args.status, resultNote: args.resultNote }),
    }),

  /** toggleStar: PATCH /api/lotteries/{id}/star */
  toggleStar: (args: { id: number; starred: boolean }) =>
    request<{ item: Item }>(`/api/lotteries/${args.id}/star`, {
      method: "PATCH",
      body: JSON.stringify({ starred: args.starred }),
    }),

  /** deleteLottery: DELETE /api/lotteries/{id} */
  deleteLottery: (args: { id: number }) =>
    request<{ ok: boolean }>(`/api/lotteries/${args.id}`, { method: "DELETE" }),

  /** 仅空表灌入演示数据 */
  seedLotteries: () =>
    request<{ seeded: number; total: number }>("/api/lotteries/seed", { method: "POST" }),
};

export type ApiResponse<K extends keyof typeof api> = Awaited<ReturnType<(typeof api)[K]>>;
