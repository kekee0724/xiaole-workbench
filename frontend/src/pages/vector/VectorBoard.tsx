import { useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api, type Conversation, type Doc, type Overview } from "./api";
import "./vector.css";

const SENDER_LABEL: Record<string, string> = {
  them: "对方",
  me: "我",
  system: "系统",
  log: "检查记录",
};
const EXAMPLES = ["示例科技", "杭州 15k", "长期项目", "远程面试", "简历", "深圳 Java"];

function senderLabel(s: string | null): string {
  return s ? (SENDER_LABEL[s] ?? s) : "未知";
}
function fmtTime(iso: string | null): string {
  if (!iso) return "还没入库过";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString("zh-CN", { month: "numeric", day: "numeric", hour: "2-digit", minute: "2-digit" });
}
function dayLabel(ts: string | null): string {
  if (!ts) return "无时间";
  const day = ts.slice(0, 10);
  const today = new Date().toLocaleDateString("sv-SE");
  if (day === today) return "今天";
  const y = new Date(Date.now() - 86400000).toLocaleDateString("sv-SE");
  if (day === y) return "昨天";
  return day;
}
function timeLabel(ts: string | null): string {
  if (!ts) return "";
  return ts.length >= 16 ? ts.slice(11, 16) : ts;
}

/** 把查询词在原文里标黄（只标长度≥2 的词，避免单字满屏黄）。 */
function highlight(text: string, query: string): ReactNode {
  const words = [...new Set(query.split(/\s+/).filter((w) => w.length >= 2))];
  if (!words.length) return text;
  const pattern = new RegExp(`(${words.map((w) => w.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")).join("|")})`, "gi");
  const parts = text.split(pattern);
  return parts.map((p, i) =>
    words.some((w) => w.toLowerCase() === p.toLowerCase()) ? <mark key={i}>{p}</mark> : <span key={i}>{p}</span>,
  );
}

function Avatar({ doc }: { doc: Doc }) {
  const isMe = doc.sender === "me";
  const label = isMe ? "我" : (doc.contact?.slice(0, 1) ?? "对");
  return (
    <span
      aria-hidden="true"
      className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-sm font-bold"
      style={{
        background: isMe ? "var(--vb-me-bg)" : "var(--vb-agent-bg)",
        color: isMe ? "var(--vb-me-strong)" : "var(--accent)",
      }}
    >
      {label}
    </span>
  );
}

/** 对话式消息：对方在左、我在右，系统与检查记录居中。 */
function ChatMessage({
  doc,
  score,
  query,
  showHead,
  onDelete,
}: {
  doc: Doc;
  score?: number;
  query: string;
  showHead: boolean;
  onDelete: (id: number) => void;
}) {
  const [open, setOpen] = useState(false);
  const [confirmDel, setConfirmDel] = useState(false);
  const isMe = doc.sender === "me";
  const isThem = doc.sender === "them";
  const centered = !isMe && !isThem;
  const head = [doc.company, doc.contact, doc.jobTitle, doc.city, doc.salary].filter(Boolean).join(" · ");
  const long = doc.text.length > 360;
  const body = highlight(open || !long ? doc.text : `${doc.text.slice(0, 360)}…`, query);

  const footer = (
    <div className={`mt-1.5 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs ${isMe ? "justify-end" : ""}`}>
      {score !== undefined && score > 0 && (
        <span className="flex items-center gap-1.5">
          <span className="score-track inline-block w-16 align-middle" aria-hidden="true">
            <span className="score-fill block" style={{ width: `${Math.min(100, Math.round(score * 100))}%` }} />
          </span>
          <span className="num mono font-semibold" style={{ color: "var(--vb-green)" }}>{score.toFixed(3)}</span>
        </span>
      )}
      {long && (
        <button
          type="button"
          className="min-h-0 font-medium"
          style={{ color: isMe ? "var(--vb-on-accent)" : "var(--accent)", opacity: isMe ? 0.9 : 1 }}
          onClick={() => setOpen((v) => !v)}
        >
          {open ? "收起" : "展开全文"}
        </button>
      )}
      {confirmDel ? (
        <>
          <span style={{ color: isMe ? "var(--vb-on-accent)" : "var(--vb-red)" }}>删掉这条？</span>
          <button
            type="button"
            className="min-h-0 font-semibold"
            style={{ color: isMe ? "var(--vb-on-accent)" : "var(--vb-red)" }}
            onClick={() => onDelete(doc.id)}
          >
            确认删除
          </button>
          <button
            type="button"
            className="min-h-0"
            style={{ color: isMe ? "var(--vb-on-accent)" : "var(--dim)", opacity: 0.85 }}
            onClick={() => setConfirmDel(false)}
          >
            取消
          </button>
        </>
      ) : (
        <button
          type="button"
          className="min-h-0"
          style={{ color: isMe ? "var(--vb-on-accent)" : "var(--dim)", opacity: 0.75 }}
          onClick={() => setConfirmDel(true)}
        >
          删除
        </button>
      )}
    </div>
  );

  if (centered) {
    return (
      <div className="flex justify-center px-2">
        <div
          className="w-full max-w-[92%] rounded-2xl px-3.5 py-2.5 sm:max-w-[80%]"
          style={{ background: "var(--vb-surface2)", color: "var(--dim)" }}
        >
          <p className="text-center text-xs font-medium">
            {senderLabel(doc.sender)}
            {doc.ts ? ` · ${doc.ts}` : ""}
            {showHead && head ? ` · ${head}` : ""}
          </p>
          <p className="mt-1 text-sm leading-relaxed break-words whitespace-pre-wrap">{body}</p>
          {footer}
        </div>
      </div>
    );
  }

  return (
    <div className={`flex items-start gap-2.5 ${isMe ? "flex-row-reverse" : ""}`}>
      <Avatar doc={doc} />
      <div className={`flex min-w-0 max-w-[82%] flex-col sm:max-w-[72%] ${isMe ? "items-end" : "items-start"}`}>
        <p className="px-1 text-xs" style={{ color: "var(--dim)" }}>
          {isMe ? "我" : (doc.contact ?? "对方")}
          {showHead && head ? ` · ${head}` : ""}
          {doc.ts ? <span className="num mono ml-1.5">{doc.ts}</span> : null}
        </p>
        <div
          className="mt-1 px-3.5 py-2.5 text-[0.9375rem] leading-relaxed break-words whitespace-pre-wrap shadow-sm"
          style={
            isMe
              ? {
                  background: "var(--accent)",
                  color: "var(--vb-on-accent)",
                  borderRadius: "1.15rem 0.35rem 1.15rem 1.15rem",
                }
              : {
                  background: "var(--surface)",
                  color: "var(--text)",
                  border: "1px solid var(--border)",
                  borderRadius: "0.35rem 1.15rem 1.15rem 1.15rem",
                }
          }
        >
          {body}
          {footer}
        </div>
      </div>
    </div>
  );
}

function DayDivider({ label }: { label: string }) {
  return (
    <div className="flex justify-center" aria-hidden="true">
      <span
        className="num rounded-full px-2.5 py-0.5 text-xs"
        style={{ background: "var(--vb-surface2)", color: "var(--dim)" }}
      >
        {label}
      </span>
    </div>
  );
}

/** 向量看板：概览统计、TF-IDF 检索、会话与 JD、粘贴导入、删除与高频词。 */
export function VectorBoard() {
  const queryClient = useQueryClient();
  const overview = useQuery({ queryKey: ["vector-overview"], queryFn: () => api.getOverview() });
  const invalidate = () => void queryClient.invalidateQueries();

  const [input, setInput] = useState("");
  const [submitted, setSubmitted] = useState("");
  const [company, setCompany] = useState("");
  const [sender, setSender] = useState("");
  const [since, setSince] = useState("");
  const [notice, setNotice] = useState("");
  const [importText, setImportText] = useState("");
  const [showImport, setShowImport] = useState(false);
  // null = 还没手动选过，默认打开最近的会话；"" = 全部最近记录
  const [selectedConv, setSelectedConv] = useState<string | null>(null);
  const [jdOpen, setJdOpen] = useState(true);
  const [editingJd, setEditingJd] = useState(false);
  const [jdDraft, setJdDraft] = useState("");

  const ov: Overview | undefined = overview.data;
  const effectiveConv =
    selectedConv !== null ? selectedConv : (ov?.conversationList[0]?.conversationId ?? "");
  const activeConv: Conversation | undefined = ov?.conversationList.find(
    (c) => c.conversationId === effectiveConv,
  );
  const isSearching = Boolean(submitted || company || sender || since);

  const search = useQuery({
    queryKey: ["vector-search", submitted, company, sender, since],
    queryFn: () => api.searchDocs({ query: submitted, company, sender, since, conversationId: "", limit: 30 }),
    enabled: isSearching,
  });
  const thread = useQuery({
    queryKey: ["vector-thread", effectiveConv],
    queryFn: () => api.searchDocs({ query: "", company: "", sender: "", since: "", conversationId: effectiveConv, limit: 200 }),
    enabled: !isSearching,
  });

  const threadDocs = useMemo(() => {
    const docs = (thread.data?.results ?? []).map((r) => r.doc);
    return [...docs].sort((a, b) => (a.ts ?? "").localeCompare(b.ts ?? "") || a.id - b.id);
  }, [thread.data]);
  const scrollRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const el = scrollRef.current;
    if (el && !isSearching) el.scrollTop = el.scrollHeight;
  }, [threadDocs, effectiveConv, isSearching]);

  const seed = useMutation({
    mutationFn: () => api.seed(),
    onSuccess: (r) =>
      setNotice(r.seeded > 0
        ? `已载入 ${r.seeded} 条虚构演示数据，词表 ${r.vocab}。`
        : `演示库已有 ${r.total} 条记录，未覆盖。`),
    onError: (e) => setNotice(`载入失败：${e instanceof Error ? e.message : "请重试"}`),
    onSettled: invalidate,
  });
  const importMut = useMutation({
    mutationFn: () => api.ingestText({ text: importText, sourceLabel: "手动导入" }),
    onSuccess: (r) => {
      setNotice(`导入完成：解析 ${r.parsed} 条，新增 ${r.added} 条，库内共 ${r.total} 条，词表 ${r.vocab}。`);
      setImportText("");
    },
    onError: (e) => setNotice(`导入失败：${e instanceof Error ? e.message : "请重试"}`),
    onSettled: invalidate,
  });
  const saveJdMut = useMutation({
    mutationFn: () => api.updateConversationJd({ conversationId: effectiveConv, jd: jdDraft }),
    onSuccess: () => {
      setNotice("JD 已保存，点开这个会话就能看到。");
      setEditingJd(false);
      setJdOpen(true);
    },
    onError: (e) => setNotice(`JD 保存失败：${e instanceof Error ? e.message : "请重试"}`),
    onSettled: invalidate,
  });
  useEffect(() => {
    setJdOpen(true);
    setEditingJd(false);
  }, [effectiveConv]);

  const deleteMut = useMutation({
    mutationFn: (id: number) => api.deleteDoc({ id }),
    onSuccess: () => setNotice("已删除，索引已重建。"),
    onError: (e) => setNotice(`删除失败：${e instanceof Error ? e.message : "请重试"}`),
    onSettled: invalidate,
  });

  const results = search.data?.results ?? [];
  const stats = useMemo(
    () =>
      ov
        ? [
            { label: "记录", value: ov.total },
            { label: "对话原文", value: ov.chatCount },
            { label: "检查记录", value: ov.logCount },
            { label: "会话", value: ov.conversations },
            { label: "公司", value: ov.companies },
            { label: "词表", value: ov.vocab },
          ]
        : [],
    [ov],
  );

  const runSearch = (q: string) => {
    setInput(q);
    setSubmitted(q.trim());
  };
  const clearSearch = () => {
    setInput("");
    setSubmitted("");
    setCompany("");
    setSender("");
    setSince("");
  };
  const openConversation = (id: string) => {
    setSelectedConv(id);
    clearSearch();
  };

  const convTitle = activeConv
    ? [activeConv.company, activeConv.contact].filter(Boolean).join(" · ") || activeConv.conversationId
    : "全部最近记录";
  const convSubtitle = activeConv
    ? [activeConv.jobTitle, activeConv.city, activeConv.salary, `${activeConv.count} 条`]
        .filter(Boolean)
        .join(" · ")
    : ov
      ? `库内 ${ov.total} 条 · ${ov.tsFrom ?? ""} ~ ${ov.tsTo ?? ""}`
      : "";

  let lastDay = "";
  const threadItems: ReactNode[] = [];
  for (const doc of threadDocs) {
    const day = dayLabel(doc.ts);
    if (day !== lastDay) {
      lastDay = day;
      threadItems.push(<DayDivider key={`day-${day}-${doc.id}`} label={day} />);
    }
    threadItems.push(
      <ChatMessage
        key={doc.id}
        doc={doc}
        query=""
        showHead={!activeConv}
        onDelete={(id) => deleteMut.mutate(id)}
      />,
    );
  }

  return (
    <div className="vector-board min-h-screen bg-[var(--bg)] text-[var(--text)]">
      <main className="mx-auto w-full max-w-4xl px-3 pb-16 sm:px-4">
        {/* 顶部：标题 + 检索 */}
        <section className="pt-4">
          <div className="flex flex-wrap items-baseline gap-x-3 gap-y-1 px-1">
            <h1 className="text-xl font-bold">向量检索</h1>
            <p className="text-sm" style={{ color: "var(--dim)" }}>
              {ov
                ? ov.total
                  ? `库内 ${ov.total} 条 · ${ov.tsFrom ?? ""} ~ ${ov.tsTo ?? ""}`
                  : "库里还没有记录"
                : "加载中…"}
            </p>
            <button
              type="button"
              className="chip ml-auto"
              disabled={seed.isPending}
              onClick={() => seed.mutate()}
            >
              {seed.isPending ? "载入中…" : "载入演示数据"}
            </button>
          </div>

          <form
            className="card mt-3 p-3"
            onSubmit={(e) => {
              e.preventDefault();
              setSubmitted(input.trim());
            }}
          >
            <div className="flex gap-2">
              <input
                aria-label="检索关键词"
                className="field min-w-0 flex-1"
                placeholder="搜示例公司、岗位、城市、薪资、记录内容…"
                value={input}
                onChange={(e) => setInput(e.target.value)}
              />
              <button type="submit" className="primary-btn">
                检索
              </button>
              {isSearching && (
                <button type="button" className="chip" onClick={clearSearch}>
                  回到对话
                </button>
              )}
            </div>
            <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
              {EXAMPLES.map((ex) => (
                <button
                  key={ex}
                  type="button"
                  className={`chip ${submitted === ex ? "active" : ""}`}
                  onClick={() => runSearch(ex)}
                >
                  {ex}
                </button>
              ))}
            </div>
            <div className="mt-3 grid grid-cols-3 gap-2">
              <label className="text-xs" style={{ color: "var(--dim)" }}>
                公司
                <select
                  aria-label="按公司过滤"
                  className="field mt-1"
                  value={company}
                  onChange={(e) => setCompany(e.target.value)}
                >
                  <option value="">全部公司</option>
                  {(ov?.companyList ?? []).map((c) => (
                    <option key={c.company} value={c.company}>
                      {c.company}（{c.count}）
                    </option>
                  ))}
                </select>
              </label>
              <label className="text-xs" style={{ color: "var(--dim)" }}>
                发送方
                <select
                  aria-label="按发送方过滤"
                  className="field mt-1"
                  value={sender}
                  onChange={(e) => setSender(e.target.value)}
                >
                  <option value="">全部</option>
                  <option value="them">对方</option>
                  <option value="me">我</option>
                  <option value="system">系统</option>
                  <option value="log">检查记录</option>
                </select>
              </label>
              <label className="text-xs" style={{ color: "var(--dim)" }}>
                起始日期
                <input
                  aria-label="起始日期"
                  type="date"
                  className="field mt-1"
                  value={since}
                  onChange={(e) => setSince(e.target.value)}
                />
              </label>
            </div>
          </form>

          {notice && (
            <p
              role="status"
              className="mt-3 rounded-xl px-3 py-2 text-sm"
              style={{ background: "var(--vb-accent-soft)", color: "var(--accent)" }}
            >
              {notice}
            </p>
          )}
          {overview.error && (
            <p className="mt-3 rounded-xl px-3 py-2 text-sm" style={{ background: "var(--vb-red-bg)", color: "var(--vb-red)" }}>
              概览没加载出来，刷新页面再试。
            </p>
          )}
          {ov && ov.total > 0 && ov.chatCount === 0 && (
            <p className="mt-3 rounded-xl px-3 py-2 text-sm font-medium" style={{ background: "var(--vb-amber-bg)", color: "var(--vb-amber)" }}>
              当前仅含检查记录，对话原文尚未导入——使用「载入演示数据」或下方「手动导入」后即可按对话查看。
            </p>
          )}
        </section>

        {/* 对话区 / 检索结果 */}
        {isSearching ? (
          <section className="mt-5">
            <h2 className="px-1 text-base font-semibold">
              {submitted ? (
                <>
                  「{submitted}」命中 <span className="num">{results.length}</span> 条
                  <span className="ml-2 text-xs font-normal" style={{ color: "var(--dim)" }}>
                    按余弦相似度排序，分数越高越相关
                  </span>
                </>
              ) : (
                "过滤结果"
              )}
            </h2>
            {search.isPending ? (
              <p className="mt-3 px-1 text-sm" style={{ color: "var(--dim)" }}>检索中…</p>
            ) : search.error ? (
              <p className="mt-3 px-1 text-sm" style={{ color: "var(--vb-red)" }}>检索失败，稍后再试。</p>
            ) : results.length === 0 ? (
              <div className="card mt-3 p-4 text-sm" style={{ color: "var(--dim)" }}>
                没有命中。换个说法试试：示例公司名、城市+薪资，或记录里的原话片段。
              </div>
            ) : (
              <div
                className="mt-3 flex flex-col gap-4 rounded-3xl border bg-[var(--bg)] p-3 sm:p-4"
                style={{ borderColor: "var(--border)" }}
              >
                {results.map(({ score, doc }) => (
                  <ChatMessage
                    key={doc.id}
                    doc={doc}
                    score={submitted ? score : undefined}
                    query={submitted}
                    showHead
                    onDelete={(id) => deleteMut.mutate(id)}
                  />
                ))}
              </div>
            )}
          </section>
        ) : (
          <section
            aria-label="记录对话"
            className="card mt-4 flex overflow-hidden !rounded-3xl md:h-[72vh] md:min-h-[520px]"
          >
            <div className="flex min-w-0 flex-1 flex-col md:flex-row">
              <nav
                aria-label="会话列表"
                className="shrink-0 border-b md:w-64 md:overflow-y-auto md:border-r md:border-b-0"
                style={{ borderColor: "var(--border)" }}
              >
                <div className="flex gap-1.5 overflow-x-auto p-2 md:flex-col md:overflow-visible">
                  <button
                    type="button"
                    aria-pressed={effectiveConv === ""}
                    className={`shrink-0 rounded-2xl px-3 py-2 text-left md:w-full ${
                      effectiveConv === "" ? "bg-[var(--vb-accent-soft)]" : "hover:bg-[var(--vb-surface2)]"
                    }`}
                    onClick={() => openConversation("")}
                  >
                    <span className="block text-sm font-semibold whitespace-nowrap">全部最近记录</span>
                    <span className="num block text-xs whitespace-nowrap" style={{ color: "var(--dim)" }}>
                      {ov ? `${ov.total} 条` : ""}
                    </span>
                  </button>
                  {(ov?.conversationList ?? []).map((c) => {
                    const title = [c.company, c.contact].filter(Boolean).join(" · ") || c.conversationId;
                    const active = effectiveConv === c.conversationId;
                    return (
                      <button
                        key={c.conversationId}
                        type="button"
                        aria-pressed={active}
                        className={`flex shrink-0 items-center gap-2.5 rounded-2xl px-3 py-2 text-left md:w-full ${
                          active ? "bg-[var(--vb-accent-soft)]" : "hover:bg-[var(--vb-surface2)]"
                        }`}
                        onClick={() => openConversation(c.conversationId)}
                      >
                        <span
                          aria-hidden="true"
                          className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-sm font-bold"
                          style={{ background: "var(--vb-agent-bg)", color: "var(--accent)" }}
                        >
                          {(c.contact ?? c.company ?? "聊").slice(0, 1)}
                        </span>
                        <span className="min-w-0">
                          <span className="block truncate text-sm font-semibold whitespace-nowrap md:whitespace-normal">
                            {title}
                          </span>
                          <span
                            className="num block truncate text-xs whitespace-nowrap md:whitespace-normal"
                            style={{ color: "var(--dim)" }}
                          >
                            {[c.jobTitle, c.city, c.salary].filter(Boolean).join(" · ") || `${c.count} 条`}
                            {c.lastTs ? ` · ${timeLabel(c.lastTs)}` : ""}
                          </span>
                        </span>
                        <span
                          className="num ml-auto hidden shrink-0 rounded-full px-1.5 text-xs md:block"
                          style={{ background: "var(--vb-surface2)", color: "var(--dim)" }}
                        >
                          {c.count}
                        </span>
                      </button>
                    );
                  })}
                  {ov && ov.conversationList.length === 0 && (
                    <p className="max-w-56 px-3 py-2 text-xs" style={{ color: "var(--dim)" }}>
                      记录入库后，这里按示例公司/联系人列出每个会话。
                    </p>
                  )}
                </div>
              </nav>

              <div className="flex min-w-0 flex-1 flex-col">
                <header className="flex items-center gap-2.5 border-b px-4 py-3" style={{ borderColor: "var(--border)" }}>
                  <span
                    aria-hidden="true"
                    className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-sm font-bold"
                    style={{ background: "var(--vb-agent-bg)", color: "var(--accent)" }}
                  >
                    {(activeConv?.contact ?? activeConv?.company ?? "聊").slice(0, 1)}
                  </span>
                  <div className="min-w-0">
                    <h2 className="truncate text-base font-semibold">{convTitle}</h2>
                    {convSubtitle && (
                      <p className="num truncate text-xs" style={{ color: "var(--dim)" }}>{convSubtitle}</p>
                    )}
                  </div>
                </header>

                {/* 岗位 JD：点开对话置顶展示，可收起、可补录 */}
                {activeConv && (
                  <div
                    className="border-b px-4 py-2.5"
                    style={{ borderColor: "var(--border)", background: "rgba(16, 50, 74, 0.35)" }}
                  >
                    <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
                      <h3 className="text-sm font-semibold">岗位 JD</h3>
                      {[activeConv.jobTitle, activeConv.city, activeConv.salary]
                        .filter(Boolean)
                        .map((x) => (
                          <span key={x} className="rounded-full px-2 py-0.5 text-xs font-medium" style={{ background: "var(--surface)" }}>
                            {x}
                          </span>
                        ))}
                      <span className="ml-auto flex gap-3 text-sm">
                        <button
                          type="button"
                          className="min-h-0 font-medium"
                          style={{ color: "var(--accent)" }}
                          aria-expanded={jdOpen}
                          onClick={() => setJdOpen((v) => !v)}
                        >
                          {jdOpen ? "收起 JD" : "展开 JD"}
                        </button>
                        {!editingJd && (
                          <button
                            type="button"
                            className="min-h-0"
                            style={{ color: "var(--dim)" }}
                            onClick={() => {
                              setJdDraft(activeConv.jd ?? "");
                              setEditingJd(true);
                              setJdOpen(true);
                            }}
                          >
                            {activeConv.jd ? "编辑 JD" : "补录 JD"}
                          </button>
                        )}
                      </span>
                    </div>
                    {jdOpen &&
                      (editingJd ? (
                        <div className="mt-2">
                          <textarea
                            aria-label="岗位 JD 原文"
                            className="field min-h-32 text-sm"
                            placeholder="把这个岗位的 JD 原文粘贴进来…"
                            value={jdDraft}
                            onChange={(e) => setJdDraft(e.target.value)}
                          />
                          <div className="mt-2 flex gap-2">
                            <button
                              type="button"
                              className="primary-btn"
                              disabled={saveJdMut.isPending}
                              onClick={() => saveJdMut.mutate()}
                            >
                              {saveJdMut.isPending ? "保存中…" : "保存 JD"}
                            </button>
                            <button type="button" className="chip" onClick={() => setEditingJd(false)}>
                              取消
                            </button>
                          </div>
                        </div>
                      ) : activeConv.jd ? (
                        <p className="mt-1.5 max-h-44 overflow-y-auto pr-1 text-sm leading-relaxed break-words whitespace-pre-wrap">
                          {activeConv.jd}
                        </p>
                      ) : (
                        <p className="mt-1.5 text-sm leading-relaxed" style={{ color: "var(--dim)" }}>
                          这个会话还没存 JD 原文
                          {[activeConv.jobTitle, activeConv.city, activeConv.salary].filter(Boolean).length
                            ? `，已知岗位信息：${[activeConv.jobTitle, activeConv.city, activeConv.salary].filter(Boolean).join(" · ")}。`
                            : "。"}
                          可在手动导入的 JSONL 里带 jd 字段，或点「补录 JD」粘贴虚构示例 JD。
                        </p>
                      ))}
                  </div>
                )}

                <div
                  ref={scrollRef}
                  className="h-[62vh] min-h-[420px] flex-1 overflow-y-auto bg-[var(--bg)] px-3 py-4 sm:px-4 md:h-auto"
                >
                  {thread.isPending || overview.isPending ? (
                    <p className="text-center text-sm" style={{ color: "var(--dim)" }}>加载对话中…</p>
                  ) : thread.error ? (
                    <p className="text-center text-sm" style={{ color: "var(--vb-red)" }}>对话没加载出来，刷新页面再试。</p>
                  ) : threadDocs.length === 0 ? (
                    <div className="mx-auto max-w-sm pt-10 text-center text-sm leading-relaxed" style={{ color: "var(--dim)" }}>
                      {ov && ov.total === 0 ? (
                        <>
                          库里还没有记录。
                          <br />
                          点上方「载入演示数据」灌入虚构演示语料，或展开下方「手动导入」粘贴内容。
                        </>
                      ) : (
                        "这个会话还没有消息。"
                      )}
                    </div>
                  ) : (
                    <div className="flex flex-col gap-4">{threadItems}</div>
                  )}
                </div>
                <p className="border-t px-4 py-2 text-xs" style={{ borderColor: "var(--border)", color: "var(--dim)" }}>
                  对方在左、我在右，系统与检查记录居中。想找某句话，用上方检索。
                </p>
              </div>
            </div>
          </section>
        )}

        {/* 库状态 */}
        {ov && (
          <section className="mt-8">
            <div className="flex flex-wrap items-center gap-3 px-1">
              <h2 className="text-base font-semibold">库状态</h2>
              <span className="text-xs" style={{ color: "var(--dim)" }}>
                上次入库 {fmtTime(ov.lastIngestAt)}
              </span>
              <button
                type="button"
                className="primary-btn ml-auto"
                disabled={seed.isPending}
                onClick={() => seed.mutate()}
              >
                {seed.isPending ? "载入中…" : "载入演示数据"}
              </button>
            </div>

            <div className="card mt-3 grid grid-cols-3 gap-y-4 p-4 sm:grid-cols-6">
              {stats.map((s) => (
                <div key={s.label} className="text-center">
                  <div className="num mono text-2xl font-bold">{s.value}</div>
                  <div className="mt-0.5 text-xs" style={{ color: "var(--dim)" }}>{s.label}</div>
                </div>
              ))}
            </div>

            <div className="card mt-3 grid gap-6 p-4 sm:grid-cols-2">
              <div>
                <h3 className="text-sm font-semibold">来源</h3>
                {ov.sources.length ? (
                  <ul className="mt-2 flex flex-col gap-1.5 text-sm">
                    {ov.sources.map((s) => (
                      <li key={s.source} className="flex justify-between gap-2">
                        <span className="mono break-all">{s.source}</span>
                        <span className="num shrink-0" style={{ color: "var(--dim)" }}>{s.count} 条</span>
                      </li>
                    ))}
                  </ul>
                ) : (
                  <p className="mt-2 text-sm" style={{ color: "var(--dim)" }}>暂无</p>
                )}
              </div>
              <div>
                <h3 className="text-sm font-semibold">发送方</h3>
                <ul className="mt-2 flex flex-col gap-1.5 text-sm">
                  {ov.senders.map((s) => (
                    <li key={s.sender} className="flex justify-between gap-2">
                      <span>{senderLabel(s.sender)}</span>
                      <span className="num" style={{ color: "var(--dim)" }}>{s.count} 条</span>
                    </li>
                  ))}
                </ul>
              </div>
            </div>

            {ov.topTerms.length > 0 && (
              <div className="card mt-3 p-4">
                <h3 className="text-sm font-semibold">高频词</h3>
                <p className="mt-1 text-xs" style={{ color: "var(--dim)" }}>词表里出现最广的词，点一个直接检索。</p>
                <div className="mt-2.5 flex flex-wrap gap-1.5">
                  {ov.topTerms.slice(0, 24).map((t) => (
                    <button key={t.term} type="button" className="chip" onClick={() => runSearch(t.term)}>
                      {t.term}
                      <span className="num mono text-xs opacity-70">{t.df}</span>
                    </button>
                  ))}
                </div>
              </div>
            )}

            <div className="card mt-3 p-4">
              <button
                type="button"
                className="flex w-full items-center justify-between text-left"
                aria-expanded={showImport}
                onClick={() => setShowImport((v) => !v)}
              >
                <span className="text-sm font-semibold">手动导入</span>
                <span className="text-sm" style={{ color: "var(--accent)" }}>{showImport ? "收起" : "展开"}</span>
              </button>
              {showImport && (
                <div className="mt-3">
                  <p className="text-xs leading-relaxed" style={{ color: "var(--dim)" }}>
                    粘贴记录导出（JSONL 每行一条，字段 conversation_id/company/contact/job_title/city/salary/jd/sender/ts/text，jd 是岗位描述原文）或纯文本一行一条。入库自动脱敏手机号/身份证/邮箱/长号码，重复内容自动去重。
                  </p>
                  <textarea
                    aria-label="要导入的内容"
                    className="field mono mt-2 min-h-32 text-sm"
                    placeholder={'{"company":"示例科技","contact":"演示联系人A","sender":"them","ts":"2026-01-01 10:00","text":"…"}'}
                    value={importText}
                    onChange={(e) => setImportText(e.target.value)}
                  />
                  <button
                    type="button"
                    className="primary-btn mt-2"
                    disabled={importMut.isPending || !importText.trim()}
                    onClick={() => importMut.mutate()}
                  >
                    {importMut.isPending ? "入库中…" : "导入并建索引"}
                  </button>
                </div>
              )}
              <p className="mt-3 text-xs leading-relaxed" style={{ color: "var(--dim)" }}>
                向量口径：中文单字/bigram/trigram + 英文数字词的 TF-IDF 稀疏向量，余弦相似度；cyrb53 哈希去重、入库脱敏；不调外部 embedding 接口，不读取本地私人文件。
              </p>
            </div>
          </section>
        )}
      </main>
    </div>
  );
}
