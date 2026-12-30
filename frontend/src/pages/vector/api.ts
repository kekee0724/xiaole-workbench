// REST 客户端：与 Spring Boot 后端 /api/vector 一一对应。
// 移植源通过 @hatch/space-sdk 的 createActionClient 调用 actions；
// 开源移植版改为标准 fetch，调用真实 REST 接口并解包 common.ApiResponse。

export interface Doc {
  id: number;
  source: string | null;
  conversationId: string | null;
  company: string | null;
  contact: string | null;
  jobTitle: string | null;
  city: string | null;
  salary: string | null;
  jd: string | null;
  sender: string | null;
  ts: string | null;
  text: string;
}

export interface DocInput {
  source?: string | null;
  conversation_id?: string | null;
  company?: string | null;
  contact?: string | null;
  job_title?: string | null;
  city?: string | null;
  salary?: string | null;
  jd?: string | null;
  sender?: string | null;
  ts?: string | null;
  text: string;
}

export interface SourceCount { source: string; count: number }
export interface SenderCount { sender: string; count: number }
export interface CompanyCount { company: string; count: number }
export interface TopTerm { term: string; df: number }

export interface Conversation {
  conversationId: string;
  company: string | null;
  contact: string | null;
  jobTitle: string | null;
  city: string | null;
  salary: string | null;
  jd: string | null;
  count: number;
  lastTs: string | null;
}

export interface Overview {
  total: number;
  conversations: number;
  companies: number;
  vocab: number;
  chatCount: number;
  logCount: number;
  tsFrom: string | null;
  tsTo: string | null;
  sources: SourceCount[];
  senders: SenderCount[];
  companyList: CompanyCount[];
  conversationList: Conversation[];
  topTerms: TopTerm[];
  recent: Doc[];
  lastIngestAt: string | null;
  syncRequestedAt: string | null;
}

export interface SearchHit { score: number; doc: Doc }
export interface SearchResult {
  results: SearchHit[];
  queryTerms: string[];
  matchedTerms: string[];
}

export interface IngestResult { added: number; total: number; vocab: number }
export interface ImportResult extends IngestResult { parsed: number }
export interface UpdateResult { updated: number }
export interface RebuildResult { total: number; vocab: number }
export interface SeedResult { seeded: number; total: number; vocab: number }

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
  getOverview: () => request<Overview>("/api/vector/overview"),

  searchDocs: (args: {
    query: string;
    company?: string;
    sender?: string;
    since?: string;
    conversationId?: string;
    limit?: number;
  }) => {
    const p = new URLSearchParams();
    p.set("query", args.query);
    if (args.company) p.set("company", args.company);
    if (args.sender) p.set("sender", args.sender);
    if (args.since) p.set("since", args.since);
    if (args.conversationId) p.set("conversationId", args.conversationId);
    p.set("limit", String(args.limit ?? 20));
    return request<SearchResult>(`/api/vector/search?${p.toString()}`);
  },

  ingestDocs: (args: { docs: DocInput[]; sourceLabel?: string }) =>
    request<IngestResult>("/api/vector/docs", {
      method: "POST",
      body: JSON.stringify(args),
    }),

  ingestText: (args: { text: string; sourceLabel?: string }) =>
    request<ImportResult>("/api/vector/import-text", {
      method: "POST",
      body: JSON.stringify(args),
    }),

  updateConversationJd: (args: { conversationId: string; jd: string }) =>
    request<UpdateResult>(
      `/api/vector/conversations/${encodeURIComponent(args.conversationId)}/jd`,
      { method: "PUT", body: JSON.stringify({ jd: args.jd }) },
    ),

  deleteDoc: (args: { id: number }) =>
    request<RebuildResult>(`/api/vector/docs/${args.id}`, { method: "DELETE" }),

  /** 仅空表灌入全虚构演示数据 */
  seed: () => request<SeedResult>("/api/vector/seed", { method: "POST", body: "{}" }),
};

export type ApiResponse<K extends keyof typeof api> = Awaited<ReturnType<(typeof api)[K]>>;
