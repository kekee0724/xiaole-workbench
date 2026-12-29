// 知识库 RAG 看板 — 额外新增模块（不占每日一个模块名额）
// 真实调用 /api/knowledge 系列 REST，展示大 PDF 流式入库状态机、父子 chunk、双 hash 幂等、
// 权限前置过滤的混合检索、带引用问答与 Recall@5 评测。
import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Alert,
  Badge,
  Button,
  Card,
  Col,
  Empty,
  Input,
  Progress,
  Row,
  Segmented,
  Select,
  Space,
  Table,
  Tabs,
  Tag,
  Tooltip,
  Typography,
} from "antd";
import {
  CheckCircleOutlined,
  DatabaseOutlined,
  FilePdfOutlined,
  LinkOutlined,
  ReloadOutlined,
  SearchOutlined,
  SafetyCertificateOutlined,
  ThunderboltOutlined,
} from "@ant-design/icons";
import { api, type DocumentItem, type JobItem, type QaResult, type Scope, type SearchHit, type SearchResult } from "./api";
import "./knowledge.css";

const { Title, Text, Paragraph } = Typography;

const STAGE_LABEL: Record<string, string> = {
  PENDING: "PENDING 入队",
  PARSING: "PARSING 解析",
  CHUNKING: "CHUNKING 分块",
  EMBEDDING: "EMBEDDING 向量化",
  INDEXED: "INDEXED 已索引",
  FAILED: "FAILED 失败",
};

const STAGE_COLOR: Record<string, string> = {
  PENDING: "default",
  PARSING: "processing",
  CHUNKING: "cyan",
  EMBEDDING: "blue",
  INDEXED: "success",
  FAILED: "error",
};

const QA_SAMPLES = [
  { label: "事实查询", question: "X200 网关的工作温度范围是多少" },
  { label: "步骤操作", question: "X200 首次安装的步骤是什么" },
  { label: "表格数值", question: "规格表中额定功耗和峰值功耗是多少" },
  { label: "跨页综合", question: "现场无法联网且指示灯红灯闪烁如何排查" },
];

function fmtSize(bytes: number): string {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  return `${Math.max(1, Math.round(bytes / 1024))} KB`;
}

function fmtDuration(ms: number): string {
  if (ms >= 60_000) {
    const s = Math.round(ms / 1000);
    return `${Math.floor(s / 60)} 分 ${s % 60} 秒`;
  }
  return ms > 0 ? `${(ms / 1000).toFixed(1)} 秒` : "—";
}

function shortHash(hash: string): string {
  return hash ? `${hash.slice(0, 10)}…${hash.slice(-4)}` : "—";
}

function StageBadge({ stage }: { stage: string }) {
  return <Tag color={STAGE_COLOR[stage] ?? "default"}>{STAGE_LABEL[stage] ?? stage}</Tag>;
}

function JobCard({ job }: { job: JobItem }) {
  const queryClient = useQueryClient();
  const retry = useMutation({
    mutationFn: () => api.retryJob(job.id),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ["knowledge"] }),
  });
  const isDuplicate = job.errorMessage.includes("DUPLICATE_FILE_REJECTED");
  return (
    <div className={`kb-job ${job.stage === "FAILED" ? "kb-job-failed" : ""}`}>
      <div className="kb-job-top">
        <Space size={6} wrap>
          <Text strong className="kb-job-title">#{job.id} {job.documentTitle || `文档 #${job.documentId}`}</Text>
          <StageBadge stage={job.stage} />
          {job.attemptNo > 1 && <Tag>attempt #{job.attemptNo}</Tag>}
          {isDuplicate && <Tag color="volcano">重复文件拦截</Tag>}
        </Space>
        <Text className="kb-dim">{job.progressPercent}%</Text>
      </div>
      <Progress
        percent={job.progressPercent}
        size="small"
        showInfo={false}
        status={job.stage === "FAILED" ? "exception" : job.stage === "INDEXED" ? "success" : "active"}
        strokeColor={job.stage === "FAILED" ? "#ff7875" : "#22d3ee"}
      />
      <div className="kb-job-meta">
        <span>页码 {job.processedPages}/{job.totalPages}</span>
        <span>OCR 页 {job.ocrPages}</span>
        <span>分批 {job.batchSize} · 限流 {job.rateLimitPerMin}/min</span>
        <span>耗时 {fmtDuration(job.durationMs)}</span>
      </div>
      {job.errorMessage && (
        <div className="kb-err">
          <Text type="danger">{job.errorMessage}</Text>
          {!isDuplicate && (
            <Button size="small" danger loading={retry.isPending} onClick={() => retry.mutate()}
              icon={<ReloadOutlined />}>断点重试</Button>
          )}
        </div>
      )}
      {job.stageTrace.length > 0 && (
        <div className="kb-trace">
          {job.stageTrace.map((t, i) => (
            <Tooltip key={`${t.stage}-${i}`} title={`${t.note} · ${t.at}`}>
              <span className={`kb-trace-step ${t.stage === "FAILED" ? "kb-trace-fail" : ""}`}>
                {t.stage} {t.progressPercent}%
              </span>
            </Tooltip>
          ))}
        </div>
      )}
    </div>
  );
}

function CitationCard({ hit, index }: { hit: SearchHit; index: number }) {
  return (
    <div className="kb-hit">
      <div className="kb-hit-top">
        <Tag color="cyan">[{index}] {hit.pageStart === hit.pageEnd ? `P.${hit.pageStart}` : `P.${hit.pageStart}-P.${hit.pageEnd}`}</Tag>
        <Text strong className="kb-hit-doc">《{hit.documentTitle}》</Text>
        <Tag>{hit.chunkLevel} #{hit.chunkId}</Tag>
        {hit.parentChunkId != null && <Tag color="purple">parent #{hit.parentChunkId}</Tag>}
        {hit.contentType !== "text" && <Tag color="gold">{hit.contentType}</Tag>}
        {hit.sourceModule && <Tag color="geekblue">来源 {hit.sourceModule}</Tag>}
        {hit.businessRefType && (
          <a
            className="kb-mono"
            href={hit.targetModuleRoute || "#/knowledge"}
            title={`跳回业务记录 ${hit.businessRefType}#${hit.businessRefId}（P.${hit.pageStart}）`}
          >
            关联 {hit.businessRefType}#{hit.businessRefId} · P.{hit.pageStart} ↗
          </a>
        )}
      </div>
      <Paragraph className="kb-hit-excerpt" ellipsis={{ rows: 1 }}>{hit.excerpt}</Paragraph>
      <div className="kb-scores">
        <span>rerank <b>{hit.rerankScore.toFixed(3)}</b></span>
        <span>hybrid <b>{hit.hybridScore.toFixed(3)}</b></span>
        <span>关键词 <b>{hit.keywordScore.toFixed(3)}</b></span>
        <span>向量余弦 <b>{hit.vectorScore.toFixed(3)}</b></span>
        <span className="kb-cite">{hit.citation}</span>
      </div>
    </div>
  );
}

export function KnowledgeBoard() {
  const [activeTab, setActiveTab] = useState("overview");
  const [scope, setScope] = useState<Scope>("public");
  const [searchQuery, setSearchQuery] = useState("X200 网关的工作温度范围是多少");
  const [searchResult, setSearchResult] = useState<SearchResult | null>(null);
  const [qaQuestion, setQaQuestion] = useState("X200 首次安装的步骤是什么");
  const [qaResult, setQaResult] = useState<QaResult | null>(null);
  const [chunkLevel, setChunkLevel] = useState<string>("child");
  const [chunkDocId, setChunkDocId] = useState<number | undefined>(1);
  const [showAllJobs, setShowAllJobs] = useState(false);
  const [seedMsg, setSeedMsg] = useState("");

  const queryClient = useQueryClient();
  const { data: overview, isLoading } = useQuery({ queryKey: ["knowledge", "overview"], queryFn: api.overview });
  const { data: docs } = useQuery({ queryKey: ["knowledge", "documents"], queryFn: () => api.documents() });
  const { data: jobs } = useQuery({ queryKey: ["knowledge", "jobs"], queryFn: () => api.jobs() });
  const { data: chunks } = useQuery({
    queryKey: ["knowledge", "chunks", chunkDocId, chunkLevel],
    queryFn: () => api.chunks({ documentId: chunkDocId, level: chunkLevel || undefined, limit: 24 }),
  });
  const { data: evaluation } = useQuery({ queryKey: ["knowledge", "evaluation"], queryFn: api.evaluation });
  const { data: pipeline } = useQuery({ queryKey: ["knowledge", "pipeline"], queryFn: api.pipeline });

  const doSearch = (q: string, s: Scope = scope) => {
    if (!q.trim()) return;
    setSearchQuery(q);
    api.search({ query: q, scope: s, topK: 5 })
      .then(setSearchResult)
      .catch(() => setSearchResult(null));
  };
  const doQa = (q: string, s: Scope = scope) => {
    if (!q.trim()) return;
    setQaQuestion(q);
    api.qa({ question: q, scope: s })
      .then(setQaResult)
      .catch(() => setQaResult(null));
  };

  // 首次真实调用检索与问答接口，供总览区展示引用证据（非 mock）
  useEffect(() => {
    if (overview && !searchResult) doSearch("X200 网关的工作温度范围是多少", "public");
    if (overview && !qaResult) doQa("X200 首次安装的步骤是什么", "public");
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [overview]);

  const seedMutation = useMutation({
    mutationFn: api.seed,
    onSuccess: (r) => {
      setSeedMsg(r.seeded ? `已灌入 ${r.insertedChunks} 条 chunk` : `幂等命中：已有 ${r.totalChunks} 条 chunk，未重复造数据`);
      queryClient.invalidateQueries({ queryKey: ["knowledge"] });
    },
  });

  const flagship = overview?.flagshipDocument;
  const allJobs = [...(jobs?.items ?? overview?.jobs ?? [])].sort((a, b) => {
    const aFlag = a.documentId === flagship?.id ? 1 : 0;
    const bFlag = b.documentId === flagship?.id ? 1 : 0;
    return bFlag - aFlag || b.id - a.id;
  });
  const documents = docs?.items ?? [];

  const documentColumns = [
    {
      title: "文档 / 文件名",
      dataIndex: "title",
      key: "title",
      render: (_: string, d: DocumentItem) => (
        <div className="kb-doc-cell">
          <Space size={5}>
            <FilePdfOutlined style={{ color: "#67e8f9" }} />
            <Text strong>{d.title}</Text>
            {d.fileSizeBytes >= 100 * 1024 * 1024 && <Tag color="cyan">100MB 专项</Tag>}
          </Space>
          <div className="kb-dim kb-mono">{d.fileName} · file_hash {shortHash(d.fileHash)}</div>
          {d.sourceModule && (
            <div className="kb-dim">
              来源模块 <Tag color="geekblue" style={{ marginInlineEnd: 4 }}>{d.sourceModule}</Tag>
              {d.businessRefType && <span className="kb-mono">关联 {d.businessRefType}#{d.businessRefId}</span>}
              {d.reviewNote && <span> · {d.reviewNote}</span>}
            </div>
          )}
        </div>
      ),
    },
    {
      title: "状态 / 权限",
      dataIndex: "status",
      key: "status",
      render: (s: string, d: DocumentItem) => (
        <Space direction="vertical" size={2}>
          <StageBadge stage={s} />
          <Tag color={d.accessScope === "restricted" ? "volcano" : d.accessScope === "internal" ? "gold" : "blue"}>
            scope: {d.accessScope}
          </Tag>
        </Space>
      ),
    },
    {
      title: "页数 / 大小",
      key: "size",
      render: (_: unknown, d: DocumentItem) => (
        <div><b>{d.pageCount}</b> 页<br /><span className="kb-dim">{fmtSize(d.fileSizeBytes)}</span></div>
      ),
    },
    {
      title: "父子 chunk",
      key: "chunks",
      render: (_: unknown, d: DocumentItem) => (
        <div>
          <b>{d.chunkCount}</b>
          <div className="kb-dim">父 {d.parentChunkCount} / 子 {d.childChunkCount}</div>
        </div>
      ),
    },
    {
      title: "质量门 / OCR",
      key: "quality",
      render: (_: unknown, d: DocumentItem) => (
        <div>
          <span>覆盖 {(d.textLayerCoverage * 100).toFixed(1)}%</span>
          <div className="kb-dim">乱码 {(d.garbledRate * 100).toFixed(1)}% · OCR {d.ocrPages} 页</div>
        </div>
      ),
    },
    {
      title: "入库耗时",
      dataIndex: "ingestionDurationMs",
      key: "duration",
      render: (v: number) => <span>{fmtDuration(v)}</span>,
    },
  ];

  const chunkColumns = [
    { title: "ID", dataIndex: "id", key: "id", width: 70 },
    {
      title: "层级 / 父块",
      key: "level",
      render: (_: unknown, c: NonNullable<typeof chunks>["items"][number]) => (
        <Space size={4}>
          <Tag color={c.chunkLevel === "parent" ? "purple" : "cyan"}>{c.chunkLevel}</Tag>
          <span className="kb-dim">parent #{c.parentChunkId ?? "—"}</span>
        </Space>
      ),
    },
    {
      title: "页码",
      key: "page",
      render: (_: unknown, c: NonNullable<typeof chunks>["items"][number]) =>
        `P.${c.pageStart}${c.pageEnd !== c.pageStart ? `-P.${c.pageEnd}` : ""}`,
    },
    { title: "token", dataIndex: "tokenCount", key: "token", width: 72 },
    { title: "类型", dataIndex: "contentType", key: "type", width: 80 },
    {
      title: "策略 / content_hash",
      key: "hash",
      render: (_: unknown, c: NonNullable<typeof chunks>["items"][number]) => (
        <div className="kb-mono kb-dim">
          <div>{c.chunkStrategy}</div>
          <div>#{shortHash(c.contentHash)}</div>
        </div>
      ),
    },
    {
      title: "内容片段",
      dataIndex: "content",
      key: "content",
      ellipsis: true,
      render: (v: string) => <span className="kb-dim">{v.slice(0, 110)}…</span>,
    },
  ];

  const evalColumns = [
    { title: "查询", dataIndex: "query", key: "query" },
    { title: "类别", dataIndex: "category", key: "category", width: 90 },
    { title: "期望来源", dataIndex: "expectedSource", key: "source" },
    {
      title: "Top5 命中",
      key: "hits",
      width: 110,
      render: (_: unknown, s: NonNullable<typeof evaluation>["samples"][number]) =>
        `${s.hitsAt5} / ${s.expectedChunkIds.length} (${s.recallAt5.toFixed(2)})`,
    },
  ];

  return (
    <div className="kb-root">
      <div className="kb-header">
        <div>
          <Title level={4} className="kb-title">
            <DatabaseOutlined /> 知识库 RAG · 大 PDF 流式入库与混合检索
          </Title>
          <Text className="kb-dim">
            文档登记 → 异步状态机 → 父子 chunk → 双 hash 幂等 → 权限前置过滤 → 关键词+向量混合检索 → 带引用问答
          </Text>
        </div>
        <Space wrap>
          <Tag color="cyan" icon={<ThunderboltOutlined />}>额外新增 · 不占每日名额</Tag>
          <Button size="small" icon={<ReloadOutlined />} loading={seedMutation.isPending}
            onClick={() => seedMutation.mutate()}>幂等 seed 校验</Button>
        </Space>
      </div>
      {seedMsg && <Alert type="success" showIcon message={seedMsg} className="kb-alert" closable onClose={() => setSeedMsg("")} />}

      <div className="kb-stats">
        <div className="kb-stat-card kb-card">
          <div className="kb-stat-label">文档 / 已索引</div>
          <div className="kb-stat-value">{overview?.documentCount ?? "—"} <span>/ {overview?.indexedDocumentCount ?? "—"}</span></div>
          <div className="kb-dim">重复拦截 {overview?.duplicateRejectionCount ?? 0} 条 · 失败任务 {overview?.failedJobCount ?? 0}</div>
        </div>
        <div className="kb-stat-card kb-card">
          <div className="kb-stat-label">父子 chunk 总数</div>
          <div className="kb-stat-value">{overview?.chunkCount ?? "—"}</div>
          <div className="kb-dim">父 {overview?.parentChunkCount ?? "—"} / 子 {overview?.childChunkCount ?? "—"} · 内容哈希去重</div>
        </div>
        <div className="kb-stat-card kb-card">
          <div className="kb-stat-label">100MB 产品手册</div>
          <div className="kb-stat-value">{flagship?.pageCount ?? 1180} <span>页</span></div>
          <div className="kb-dim">{flagship ? `${flagship.chunkCount} chunk · ${fmtDuration(flagship.ingestionDurationMs)}` : "—"}</div>
        </div>
        <div className="kb-stat-card kb-card">
          <div className="kb-stat-label">Recall@5 评测</div>
          <div className="kb-stat-value kb-green">{overview?.recallAt5 ?? "—"}</div>
          <div className="kb-dim">8 条评测集真实计算 · pre-filter 权限前置</div>
        </div>
      </div>

      <Tabs
        activeKey={activeTab}
        onChange={setActiveTab}
        className="kb-tabs"
        items={[
          {
            key: "overview",
            label: "文档与入库状态机",
            children: (
              <div className="kb-stack">
                <Card size="small" className="kb-card" title={<span><FilePdfOutlined /> 文档登记列表（{documents.length}）</span>}
                  extra={<Text className="kb-dim">file_hash 唯一 · access_scope 权限域 · 文本层质量门</Text>}>
                  <div className="kb-table-wrap">
                    <Table rowKey="id" size="small" columns={documentColumns} dataSource={documents}
                      pagination={false} loading={isLoading} scroll={{ x: 960 }} />
                  </div>
                </Card>

                <Card size="small" className="kb-card"
                  title={<span><CheckCircleOutlined /> 异步入库任务状态机（{allJobs.length}）</span>}
                  extra={
                    <Space size={8}>
                      <Text className="kb-dim">PENDING → PARSING → CHUNKING → EMBEDDING → INDEXED / FAILED</Text>
                      <Button size="small" type="link" onClick={() => setShowAllJobs((v) => !v)}>
                        {showAllJobs ? "收起" : `展开全部 ${allJobs.length} 条`}
                      </Button>
                    </Space>
                  }>
                  <div className="kb-jobs-grid">
                    {allJobs.slice(0, showAllJobs ? allJobs.length : 2).map((job) => (
                      <JobCard key={job.id} job={job} />
                    ))}
                  </div>
                </Card>

                <Card size="small" className="kb-card"
                  title={<span><LinkOutlined /> 检索与问答引用速览（真实 REST 渲染）</span>}
                  extra={<Tag color="green">带引用页码 · 防幻觉</Tag>}>
                  <div className="kb-quick-grid">
                    <div>
                      <div className="kb-sub">混合检索示例：{searchQuery}</div>
                      {(searchResult?.hits ?? []).slice(0, 1).map((h, i) => (
                        <CitationCard key={h.chunkId} hit={h} index={i + 1} />
                      ))}
                    </div>
                    <div>
                      <div className="kb-sub">带引用问答示例：{qaQuestion}</div>
                      {qaResult ? (
                        <>
                          <div className="kb-qa-answer">{qaResult.answer}</div>
                          <div className="kb-dim kb-small">
                            权限前置过滤：允许 {qaResult.permissionFilter.indexedDocumentsAllowed} 个文档 /
                            排除 {qaResult.permissionFilter.indexedDocumentsExcluded} 个文档 · {qaResult.generationMode}
                          </div>
                        </>
                      ) : <Empty description="加载中" />}
                    </div>
                  </div>
                </Card>
              </div>
            ),
          },
          {
            key: "chunks",
            label: "父子 chunk 与双 hash",
            children: (
              <div className="kb-stack">
                <Alert type="info" showIcon
                  message="父子 chunk：父块保留章节上下文、子块（500-800 token / 12% 重叠）参与检索，命中后通过 parentChunkId 回溯引用。"
                  description="文件级 file_hash 去重 + chunk 级 (document_id, content_hash) 唯一约束，实现双 hash 幂等；表格/图片单独标注 content_type。" />
                <Card size="small" className="kb-card"
                  title={`chunk 列表（共 ${chunks?.total ?? 0} 条匹配，展示前 ${chunks?.items.length ?? 0}）`}
                  extra={
                    <Space wrap size={6}>
                      <Select size="small" value={chunkDocId} onChange={setChunkDocId} style={{ width: 200 }}
                        options={documents.map((d) => ({ label: d.title, value: d.id }))} />
                      <Segmented size="small" value={chunkLevel} onChange={(v) => setChunkLevel(String(v))}
                        options={["child", "parent"]} />
                    </Space>
                  }>
                  <div className="kb-table-wrap">
                    <Table rowKey="id" size="small" columns={chunkColumns} dataSource={chunks?.items ?? []}
                      pagination={false} scroll={{ x: 1020 }} />
                  </div>
                </Card>
              </div>
            ),
          },
          {
            key: "retrieval",
            label: "混合检索与问答",
            children: (
              <div className="kb-stack">
                <Card size="small" className="kb-card" title={<span><SearchOutlined /> 混合检索（BM25 近似 + 向量余弦 + rerank）</span>}
                  extra={
                    <Select size="small" value={scope} onChange={setScope} style={{ width: 130 }}
                      options={[
                        { label: "public", value: "public" },
                        { label: "internal", value: "internal" },
                        { label: "restricted", value: "restricted" },
                      ]} />
                  }>
                  <Space.Compact className="kb-full-input">
                    <Input value={searchQuery} onChange={(e) => setSearchQuery(e.target.value)}
                      placeholder="输入检索关键词，如：工作温度范围 / 额定功耗 / 故障排查"
                      onPressEnter={() => doSearch(searchQuery)} />
                    <Button type="primary" onClick={() => doSearch(searchQuery)}>检索</Button>
                  </Space.Compact>
                  <div className="kb-samples">
                    {QA_SAMPLES.map((s) => (
                      <Button key={s.label} size="small" onClick={() => doSearch(s.question)}>{s.label}</Button>
                    ))}
                    <Button size="small" type="link" onClick={() => doSearch("抽奖领奖金额阈值 重复参与")}>业务引用：抽奖规则说明 ↗</Button>
                  </div>
                  {searchResult && (
                    <>
                      <Alert className="kb-prefilter" type="warning" showIcon
                        message={`权限前置过滤（pre-filter）：scope=${searchResult.permissionFilter.requestedScope}，打分前允许 ${searchResult.permissionFilter.indexedDocumentsAllowed} 个文档、排除 ${searchResult.permissionFilter.indexedDocumentsExcluded} 个文档；候选 ${searchResult.totalCandidates} 条子块，耗时 ${searchResult.latencyMs}ms`}
                        description={searchResult.permissionFilter.ruleInterceptedDocuments > 0
                          ? `规则引擎敏感文档拦截：${searchResult.permissionFilter.ruleInterceptSummary}（命中日志可在「规则流程」页查看）`
                          : undefined} />
                      {(searchResult.hits ?? []).map((h, i) => <CitationCard key={h.chunkId} hit={h} index={i + 1} />)}
                    </>
                  )}
                </Card>

                <Card size="small" className="kb-card" title={<span><SafetyCertificateOutlined /> 带引用问答演示（不调用真实大模型）</span>}>
                  <Space.Compact className="kb-full-input">
                    <Input value={qaQuestion} onChange={(e) => setQaQuestion(e.target.value)}
                      placeholder="输入问题，查看基于检索片段拼接的带引用回答"
                      onPressEnter={() => doQa(qaQuestion)} />
                    <Button type="primary" onClick={() => doQa(qaQuestion)}>提问</Button>
                  </Space.Compact>
                  <div className="kb-samples">
                    {QA_SAMPLES.map((s) => (
                      <Button key={s.label} size="small" onClick={() => doQa(s.question)}>{s.label}：{s.question}</Button>
                    ))}
                  </div>
                  {qaResult && <div className="kb-qa-answer kb-qa-full">{qaResult.answer}</div>}
                </Card>
              </div>
            ),
          },
          {
            key: "largepdf",
            label: "大 PDF 处理与评测",
            children: (
              <div className="kb-stack">
                <Alert type="info" showIcon
                  message="100MB / 1180 页大 PDF 专项：流式逐页处理、文本层质量门 OCR 兜底、父子 chunk、双 hash 幂等、断点续跑"
                  description={pipeline?.chunkStrategy} />
                <Row gutter={[10, 10]}>
                  <Col xs={24} md={12}>
                    <Card size="small" className="kb-card" title="入库流水线（9 个关键设计）">
                      <ol className="kb-list">
                        <li><b>流式解析</b>：单页缓冲 ≤ {Math.round((pipeline?.maxPageBufferBytes ?? 262144) / 1024)}KB，逐页解析，不整文件进内存。</li>
                        <li><b>文本层质量门 OCR</b>：覆盖率 &lt; {(pipeline?.textLayerCoverageThreshold ?? 0.85) * 100}% 或乱码率 &gt; {(pipeline?.garbledRateThreshold ?? 0.05) * 100}% 触发 OCR 兜底。</li>
                        <li><b>父子 chunk</b>：父块保上下文，子块 {pipeline?.childTokenMin ?? 500}-{pipeline?.childTokenMax ?? 800} token，重叠 {(pipeline?.overlapRatio ?? 0.12) * 100}%，按标题层级+页码切分。</li>
                        <li><b>表格/图片标注</b>：content_type 单独标注 table / figure，避免跨表切断。</li>
                        <li><b>双 hash 幂等</b>：文件 file_hash 去重 + chunk content_hash 防重复入库，重复文件拦截留痕。</li>
                        <li><b>断点续跑</b>：任务分片记录 processed_pages，失败页可单页重试。</li>
                        <li><b>embedding 限流</b>：{pipeline?.embeddingBatchSize ?? 32} 条/批，{pipeline?.embeddingRateLimitPerMin ?? 60} 批/分钟。</li>
                        <li><b>权限前置过滤</b>：{pipeline?.preFilterStrategy ?? "检索前按文档权限过滤"}。</li>
                        <li><b>生产向量库</b>：{pipeline?.vectorStoreProduction ?? "pgvector"}；{pipeline?.vectorStoreScaleOut ?? "Milvus 备选"}。</li>
                      </ol>
                      <div className="kb-dim kb-small">演示版：{pipeline?.vectorStoreDemo}</div>
                    </Card>
                  </Col>
                  <Col xs={24} md={12}>
                    <Card size="small" className="kb-card" title={`Recall@5 评测集（${evaluation?.recallAt5 ?? "—"}）`}
                      extra={<Tag color="green">真实计算</Tag>}>
                      <Paragraph className="kb-dim kb-small">{evaluation?.method}</Paragraph>
                      <Paragraph className="kb-dim kb-small">{evaluation?.datasetNote}</Paragraph>
                      <div className="kb-table-wrap">
                        <Table rowKey="query" size="small" pagination={false}
                          dataSource={evaluation?.samples ?? []} columns={evalColumns} scroll={{ x: 520 }} />
                      </div>
                    </Card>
                  </Col>
                </Row>
              </div>
            ),
          },
        ]}
      />
    </div>
  );
}
