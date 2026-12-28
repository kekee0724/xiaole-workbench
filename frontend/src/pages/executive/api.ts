// REST 客户端：与 Spring Boot 后端 /api/employees 一一对应。
// 原 TS 版通过 @hatch/space-sdk 的 createActionClient 调用 actions；
// 开源移植版改为标准 fetch，调用真实 REST 接口。

export type Status = "working" | "pending" | "blocked" | "done";

export interface Employee {
  id: number;
  name: string;
  floor: number;
  duty: string;
  status: Status;
  task: string;
  sortOrder: number;
  updatedAt: string;
}

export interface EmployeeResult {
  ok: boolean;
  message: string;
  employee: Employee | null;
}

export interface SeedResult {
  seeded: number;
  total: number;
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
    throw new Error(`请求失败（HTTP ${res.status}）`);
  }
  return (await res.json()) as T;
}

type UpdateArgs = {
  name: string;
  status?: Status;
  task?: string;
  duty?: string;
  floor?: number;
};

type AddArgs = {
  name: string;
  floor: number;
  duty: string;
  status: Status;
  task: string;
};

export const api = {
  /** listEmployees: GET /api/employees */
  listEmployees: (_args?: Record<string, never>) =>
    request<{ employees: Employee[] }>("/api/employees"),

  /** updateEmployee: PUT /api/employees/{name} */
  updateEmployee: (args: UpdateArgs) =>
    request<EmployeeResult>(`/api/employees/${encodeURIComponent(args.name)}`, {
      method: "PUT",
      body: JSON.stringify({
        status: args.status,
        task: args.task,
        duty: args.duty,
        floor: args.floor,
      }),
    }),

  /** addEmployee: POST /api/employees */
  addEmployee: (args: AddArgs) =>
    request<EmployeeResult>("/api/employees", {
      method: "POST",
      body: JSON.stringify(args),
    }),

  /** removeEmployee: DELETE /api/employees/{name} */
  removeEmployee: (args: { name: string }) =>
    request<EmployeeResult>(`/api/employees/${encodeURIComponent(args.name)}`, {
      method: "DELETE",
    }),

  /** seedInitialEmployees: POST /api/employees/seed */
  seedInitialEmployees: (_args?: Record<string, never>) =>
    request<SeedResult>("/api/employees/seed", { method: "POST" }),
};
