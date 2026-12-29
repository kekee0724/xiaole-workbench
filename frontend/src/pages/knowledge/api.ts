// REST 客户端：与 Spring Boot /api/knowledge 一一对应，统一解包 common.ApiResponse。
export type Scope = "public" | "internal" | "restricted";
export type JobStage = "PENDING" | "PARSING" | "CHUNKING" | "EMBEDDING" | "INDEXED" | "FAILED";

export interface DocumentItem {
  id: number;
  title: string;
  docType: string;
  fileName: string;
  fileSizeBytes: number;
  pageCount: number;
  fileHash: string;
  status: JobStage;
  chunkCount: number;
  parentChunkCount: number;
  childChunkCount: number;
  ingestionDurationMs: number;
  accessScope: Scope;
  textLayerCoverage: number;
  garbledRate: number;
  ocrTriggered: boolean;
  ocrPages: number;
  duplicateOfId: number | null;
  duplicateRejectionNote: string;
  sourceModule: string;
  businessRefType: string;
  businessRefId: number | null;
  reviewNote: string;
  createdAt: string;
  updatedAt: string;
}

export interface StageTraceEntry {
  stage: JobStage;
  progressPercent: number;
  processedPages: number;
  note: string;
  at: string;
}

export interface JobItem {
  id: number;
  documentId: number;
  documentTitle: string;
  stage: JobStage;
  progressPercent: number;
  attemptNo: number;
  totalPages: number;
  processedPages: number;
  ocrPages: number;
  batchSize: number;
  rateLimitPerMin: number;
  errorMessage: string;
  stageTrace: StageTraceEntry[];
  startedAt: string | null;
  finishedAt: string | null;
  durationMs: number;
  createdAt: string;
}

export interface ChunkItem {
  id: number;
  documentId: number;
  documentTitle: string;
  parentChunkId: number | null;
  chunkLevel: "parent" | "child";
  chunkIndex: number;
  pageStart: number;
  pageEnd: number;
  tokenCount: number;
  chunkStrategy: string;
  contentType: string;
  content: string;
  contentHash: string;
  embeddingDimensions: number;
  createdAt: string;
}

export interface SearchHit {
  chunkId: number;
  documentId: number;
  documentTitle: string;
  parentChunkId: number | null;
  chunkLevel: string;
  pageStart: number;
  pageEnd: number;
  tokenCount: number;
  contentType: string;
  excerpt: string;
  keywordScore: number;
  vectorScore: number;
  hybridScore: number;
  rerankScore: number;
  citation: string;
  sourceModule: string;
  businessRefType: string;
  businessRefId: number | null;
  targetModuleRoute: string;
}

export interface PermissionFilter {
  requestedScope: Scope;
  allowedScopes: Scope[];
  indexedDocumentsAllowed: number;
  indexedDocumentsExcluded: number;
  strategy: string;
  note: string;
  ruleInterceptedDocuments: number;
  ruleInterceptSummary: string;
}

export interface SearchResult {
  query: string;
  scope: Scope;
  topK: number;
  hits: SearchHit[];
  totalCandidates: number;
  permissionFilter: PermissionFilter;
  latencyMs: number;
}

export interface QaResult {
  question: string;
  category: string;
  answer: string;
  citations: SearchHit[];
  retrievalCount: number;
  permissionFilter: PermissionFilter;
  generationMode: string;
}

export interface EvalSample {
  query: string;
  category: string;
  expectedSource: string;
  expectedChunkIds: number[];
  retrievedChunkIds: number[];
  hitsAt5: number;
  recallAt5: number;
}

export interface EvaluationResult {
  recallAt5: number;
  evaluatedQueries: number;
  totalRelevantChunks: number;
  hitsAt5: number;
  method: string;
  datasetNote: string;
  samples: EvalSample[];
}

export interface OverviewResult {
  documentCount: number;
  indexedDocumentCount: number;
  chunkCount: number;
  parentChunkCount: number;
  childChunkCount: number;
  jobCount: number;
  failedJobCount: number;
  duplicateRejectionCount: number;
  recallAt5: number;
  flagshipDocument: DocumentItem | null;
  jobs: JobItem[];
  defaultPermissionFilter: PermissionFilter;
}

export interface PipelineConfig {
  maxPageBufferBytes: number;
  textLayerCoverageThreshold: number;
  garbledRateThreshold: number;
  childTokenMin: number;
  childTokenMax: number;
  overlapRatio: number;
  parentTokenTarget: number;
  embeddingBatchSize: number;
  embeddingRateLimitPerMin: number;
  chunkStrategy: string;
  vectorStoreDemo: string;
  vectorStoreProduction: string;
  vectorStoreScaleOut: string;
  preFilterStrategy: string;
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(path, {
    ...init,
    headers: { "Content-Type": "application/json", ...(init?.headers ?? {}) },
  });
  if (!res.ok) {
    let message = `请求失败（HTTP ${res.status}）`;
    try {
      const body = (await res.json()) as { message?: string };
      if (body?.message) message = body.message;
    } catch {
      // 保留 HTTP 状态提示
    }
    throw new Error(message);
  }
  const envelope = (await res.json()) as { ok: boolean; message?: string; data?: T };
  if (!envelope.ok) throw new Error(envelope.message || "接口返回失败");
  return envelope.data as T;
}

export const api = {
  overview: () => request<OverviewResult>("/api/knowledge/overview"),
  documents: (params?: { status?: string; scope?: string }) => {
    const qs = new URLSearchParams();
    if (params?.status) qs.set("status", params.status);
    if (params?.scope) qs.set("scope", params.scope);
    const suffix = qs.toString() ? `?${qs}` : "";
    return request<{ items: DocumentItem[]; total: number }>(`/api/knowledge/documents${suffix}`);
  },
  documentDetail: (id: number) =>
    request<{
      document: DocumentItem;
      jobs: JobItem[];
      duplicateRejections: JobItem[];
      sampleChunks: ChunkItem[];
    }>(`/api/knowledge/documents/${id}`),
  jobs: (params?: { documentId?: number; stage?: string }) => {
    const qs = new URLSearchParams();
    if (params?.documentId) qs.set("documentId", String(params.documentId));
    if (params?.stage) qs.set("stage", params.stage);
    const suffix = qs.toString() ? `?${qs}` : "";
    return request<{ items: JobItem[]; total: number }>(`/api/knowledge/jobs${suffix}`);
  },
  retryJob: (id: number) =>
    request<{ job: JobItem; message: string }>(`/api/knowledge/jobs/${id}/retry`, {
      method: "POST",
    }),
  chunks: (params?: { documentId?: number; level?: string; page?: number; limit?: number }) => {
    const qs = new URLSearchParams();
    if (params?.documentId) qs.set("documentId", String(params.documentId));
    if (params?.level) qs.set("level", params.level);
    if (params?.page) qs.set("page", String(params.page));
    if (params?.limit) qs.set("limit", String(params.limit));
    const suffix = qs.toString() ? `?${qs}` : "";
    return request<{
      items: ChunkItem[];
      total: number;
      parentCount: number;
      childCount: number;
    }>(`/api/knowledge/chunks${suffix}`);
  },
  search: (body: { query: string; scope?: Scope; topK?: number }) =>
    request<SearchResult>("/api/knowledge/search", {
      method: "POST",
      body: JSON.stringify(body),
    }),
  qa: (body: { question: string; scope?: Scope }) =>
    request<QaResult>("/api/knowledge/qa", {
      method: "POST",
      body: JSON.stringify(body),
    }),
  seed: () =>
    request<{
      seeded: boolean;
      idempotent: boolean;
      insertedDocuments: number;
      insertedChunks: number;
      insertedJobs: number;
      totalDocuments: number;
      totalChunks: number;
      totalJobs: number;
    }>("/api/knowledge/seed", { method: "POST" }),
  submitReview: (id: number) =>
    request<{ documentId: number; instanceId: number; eventId: number; status: string }>(
      `/api/knowledge/documents/${id}/submit-review`, { method: "POST" }),
  evaluation: () => request<EvaluationResult>("/api/knowledge/evaluation"),
  pipeline: () => request<PipelineConfig>("/api/knowledge/pipeline"),
};
