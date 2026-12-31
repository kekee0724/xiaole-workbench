import { useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Card, Empty, Form, Input, Modal, Popconfirm, Progress, Select, Tag } from "antd";
import { BarChart3, Bot, ListChecks, Pencil, Plus, Trash2 } from "lucide-react";
import { api, type ModelKey, type OutsourcingRecord, type Overview, type Status, type TaskType } from "./api";
import "./outsourcing.css";

type Tab = "overview" | "records" | "models";

const MODELS: { key: ModelKey; name: string; short: string; color: string; role: string; channel: string }[] = [
  { key: "workbuddy", name: "WorkBuddy", short: "WB", color: "#2f7bff", role: "本地活主力：代码实现与构建、本地整理、含隐私截图识别", channel: "本地免费版" },
  { key: "yuanbao", name: "腾讯元宝", short: "元宝", color: "#00a854", role: "中文文案润色、视频生成、简单分析", channel: "网页版免费版" },
  { key: "chatgpt", name: "ChatGPT", short: "GPT", color: "#8b5cf6", role: "代码审查与第二意见、架构推理、英文文案", channel: "网页版免费版" },
  { key: "gemini", name: "Gemini", short: "Gem", color: "#f08c00", role: "长上下文分析、资料初筛、非隐私批量截图识别", channel: "网页版免费版" },
  { key: "grok", name: "Grok", short: "Grok", color: "#64748b", role: "热点选题、创意文案、图片/视频画面素材", channel: "网页版免费版" },
  { key: "xiaoyang", name: "小羊", short: "小羊", color: "#e05260", role: "写稿与脚本分镜、视频/封面素材、筛选分类、看板核对", channel: "协作助手" },
];
const modelOf = (k: ModelKey) => MODELS.find((m) => m.key === k) ?? MODELS[0]!;
const TASK_TYPES: TaskType[] = ["文案", "脚本分镜", "截图识别", "资料初筛", "本地整理", "代码", "视频生成", "分析", "其他"];
const STATUSES: Status[] = ["进行中", "已完成", "失败", "已弃用"];
const statusColor: Record<Status, string> = { 进行中: "processing", 已完成: "success", 失败: "error", 已弃用: "default" };

function shanghaiToday(): string {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Shanghai", year: "numeric", month: "2-digit", day: "2-digit" }).format(new Date());
}
function rateOf(records: OutsourcingRecord[]): number | null {
  const done = records.filter((r) => r.status === "已完成").length;
  const settled = records.filter((r) => r.status !== "进行中").length;
  return settled === 0 ? null : Math.round((done / settled) * 100);
}

/**
 * 外包看板：登记把活外包给各模型的记录，总览 / 记录 / 模型三视图。
 * 总览统计走 GET /api/outsourcing/overview，记录列表走 GET /api/outsourcing/records。
 */
export function OutsourcingBoard() {
  const [tab, setTab] = useState<Tab>("overview");
  const queryClient = useQueryClient();
  const recordsQuery = useQuery({ queryKey: ["outsourcing-records"], queryFn: () => api.listRecords(500) });
  const overviewQuery = useQuery({ queryKey: ["outsourcing-overview"], queryFn: () => api.getOverview() });
  const records = useMemo(() => recordsQuery.data?.records ?? [], [recordsQuery.data]);
  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ["outsourcing-records"] });
    queryClient.invalidateQueries({ queryKey: ["outsourcing-overview"] });
  };
  const loading = recordsQuery.isPending || overviewQuery.isPending;
  const error = recordsQuery.error ?? overviewQuery.error;

  return (
    <div className="outsourcing-board">
      <main className="mx-auto w-full max-w-3xl px-4 pb-10 pt-5">
        <header className="mb-4">
          <h1 className="text-xl font-bold">外包看板</h1>
          <p className="mt-1 text-sm text-[var(--dim)]">登记把活外包给各模型的记录，验收后回填状态与结果。</p>
        </header>

        <nav aria-label="外包看板视图" className="mb-4 grid grid-cols-3 gap-2">
          {([
            { key: "overview", label: "总览", Icon: BarChart3 },
            { key: "records", label: "记录", Icon: ListChecks },
            { key: "models", label: "模型", Icon: Bot },
          ] as const).map(({ key, label, Icon }) => (
            <button
              key={key}
              type="button"
              aria-label={label}
              aria-current={tab === key ? "page" : undefined}
              onClick={() => setTab(key)}
              className={`outsourcing-tab ${tab === key ? "active" : ""}`}
            >
              <Icon size={18} strokeWidth={tab === key ? 2.4 : 1.8} />
              {label}
            </button>
          ))}
        </nav>

        {loading && <p className="py-16 text-center text-sm text-[var(--dim)]">加载中…</p>}
        {error && (
          <Card className="mt-8 text-center">
            <p className="text-sm">记录加载失败</p>
            <Button className="mt-3" onClick={() => { recordsQuery.refetch(); overviewQuery.refetch(); }}>重试</Button>
          </Card>
        )}
        {!loading && !error && overviewQuery.data && tab === "overview" && (
          <OverviewView overview={overviewQuery.data} goRecords={() => setTab("records")} />
        )}
        {!loading && !error && tab === "records" && <RecordsView records={records} invalidate={invalidate} />}
        {!loading && !error && tab === "models" && <ModelsView records={records} />}
        <p className="mt-6 px-1 text-xs leading-5 text-[var(--dim)]">
          口径：这里是外包时登记的记录，不是各平台的官方用量计量；没登记的不算。完成率 = 已完成 ÷ 已了结（已完成+失败+已弃用），进行中的不进分母。本周以周一为一周开始。
        </p>
      </main>
    </div>
  );
}

function OverviewView({ overview, goRecords }: { overview: Overview; goRecords: () => void }) {
  const maxModel = Math.max(1, ...overview.models.map((m) => m.total));
  const maxType = Math.max(1, ...overview.types.map((t) => t.count));
  return (
    <div className="space-y-4">
      <Card styles={{ body: { padding: 18 } }}>
        <div className="grid grid-cols-4 text-center">
          {[
            { label: "今日", value: overview.today },
            { label: "本周", value: overview.week },
            { label: "累计", value: overview.total },
            { label: "进行中", value: overview.running },
          ].map((s) => (
            <div key={s.label}>
              <div className="num text-3xl font-bold">{s.value}</div>
              <div className="mt-1 text-xs text-[var(--dim)]">{s.label}任务</div>
            </div>
          ))}
        </div>
        <div className="mt-5 flex items-center gap-3">
          <span className="shrink-0 text-sm">整体完成率</span>
          <Progress percent={overview.overallRate ?? 0} showInfo={false} className="flex-1" />
          <span className="num shrink-0 text-sm font-semibold">
            {overview.overallRate === null ? "暂无了结" : `${overview.overallRate}%`}
          </span>
        </div>
      </Card>

      <Card title="各模型任务数" styles={{ body: { padding: 18 } }}>
        <div className="mb-2 grid grid-cols-[1fr_repeat(4,3.2rem)] items-center gap-2 text-right text-xs text-[var(--dim)]">
          <span className="text-left">模型</span><span>今日</span><span>本周</span><span>累计</span><span>完成率</span>
        </div>
        <div className="space-y-3.5">
          {MODELS.map((m) => {
            const stat = overview.models.find((x) => x.model === m.key);
            return (
              <div key={m.key}>
                <div className="num grid grid-cols-[1fr_repeat(4,3.2rem)] items-center gap-2 text-right text-sm">
                  <span className="flex items-center gap-2 text-left font-medium">
                    <span className="h-2.5 w-2.5 shrink-0 rounded-full" style={{ background: m.color }} />{m.name}
                  </span>
                  <span>{stat?.today ?? 0}</span>
                  <span>{stat?.week ?? 0}</span>
                  <span className="font-semibold">{stat?.total ?? 0}</span>
                  <span className="text-[var(--dim)]">{stat?.rate == null ? "—" : `${stat.rate}%`}</span>
                </div>
                <div className="outsourcing-track mt-1.5">
                  <div className="h-full rounded-full" style={{ width: `${((stat?.total ?? 0) / maxModel) * 100}%`, background: m.color }} />
                </div>
              </div>
            );
          })}
        </div>
      </Card>

      <Card title="按任务类型" styles={{ body: { padding: 18 } }}>
        {overview.types.length === 0 ? (
          <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="还没有登记记录" />
        ) : (
          <div className="space-y-3">
            {overview.types.map((x) => (
              <div key={x.taskType} className="flex items-center gap-3">
                <span className="w-20 shrink-0 text-sm">{x.taskType}</span>
                <div className="outsourcing-track flex-1">
                  <div className="h-full rounded-full bg-[var(--accent)]" style={{ width: `${(x.count / maxType) * 100}%` }} />
                </div>
                <span className="num w-10 shrink-0 text-right text-sm">{x.count}</span>
              </div>
            ))}
          </div>
        )}
      </Card>

      <Card title="最近记录" extra={<Button type="link" size="small" onClick={goRecords}>全部记录</Button>} styles={{ body: { padding: 8 } }}>
        {overview.recent.length === 0
          ? <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="还没有登记记录" />
          : overview.recent.map((r) => <RecordRow key={r.id} record={r} />)}
      </Card>
    </div>
  );
}

function RecordRow({ record, actions }: { record: OutsourcingRecord; actions?: React.ReactNode }) {
  const m = modelOf(record.model);
  return (
    <div className="outsourcing-row">
      <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-xl text-xs font-bold text-white" style={{ background: m.color }}>{m.short}</span>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-1.5">
          <span className="text-sm font-medium">{m.name}</span>
          <Tag color="blue" className="!mr-0">{record.taskType}</Tag>
          <Tag color={statusColor[record.status]} className="!mr-0">{record.status}</Tag>
          {record.newSession !== null && <Tag className="!mr-0">{record.newSession ? "新开会话" : "旧会话"}</Tag>}
        </div>
        <p className="mt-1 text-sm leading-5">{record.summary}</p>
        {record.result && <p className="mt-0.5 text-xs leading-5 text-[var(--dim)]">结果：{record.result}</p>}
        <p className="num mt-0.5 text-xs text-[var(--dim)]">
          {record.occurredDate}{record.occurredTime ? ` ${record.occurredTime}` : ""}{record.source ? ` · ${record.source}` : ""}
        </p>
      </div>
      {actions}
    </div>
  );
}

type FormValues = {
  occurredDate: string;
  occurredTime?: string;
  model: ModelKey;
  taskType: TaskType;
  summary: string;
  source?: string;
  status: Status;
  result?: string;
  newSession?: string;
};

function RecordsView({ records, invalidate }: { records: OutsourcingRecord[]; invalidate: () => void }) {
  const [modelFilter, setModelFilter] = useState<string>("all");
  const [typeFilter, setTypeFilter] = useState<string>("all");
  const [statusFilter, setStatusFilter] = useState<string>("all");
  const [editing, setEditing] = useState<OutsourcingRecord | null>(null);
  const [modalOpen, setModalOpen] = useState(false);
  const [formError, setFormError] = useState("");
  const [form] = Form.useForm<FormValues>();

  const filtered = records.filter((r) =>
    (modelFilter === "all" || r.model === modelFilter) &&
    (typeFilter === "all" || r.taskType === typeFilter) &&
    (statusFilter === "all" || r.status === statusFilter));

  const save = useMutation({
    mutationFn: async (v: FormValues) => {
      const payload = {
        occurredDate: v.occurredDate,
        occurredTime: v.occurredTime ? v.occurredTime : null,
        model: v.model,
        taskType: v.taskType,
        summary: v.summary.trim(),
        source: v.source?.trim() ?? "",
        status: v.status,
        result: v.result?.trim() ?? "",
        newSession: v.newSession === "yes" ? true : v.newSession === "no" ? false : null,
      };
      return editing ? api.updateRecord({ id: editing.id, ...payload }) : api.addRecord(payload);
    },
    onSuccess: () => { setModalOpen(false); setEditing(null); setFormError(""); invalidate(); },
    onError: (e) => setFormError(e instanceof Error ? e.message : "保存失败，再试一次"),
  });
  const remove = useMutation({
    mutationFn: (id: number) => api.deleteRecord({ id }),
    onSuccess: invalidate,
    onError: (e) => setFormError(e instanceof Error ? e.message : "删除失败"),
  });

  const openAdd = () => {
    setEditing(null); setFormError("");
    form.setFieldsValue({ occurredDate: shanghaiToday(), occurredTime: "", model: "workbuddy", taskType: "文案", summary: "", source: "", status: "进行中", result: "", newSession: "yes" });
    setModalOpen(true);
  };
  const openEdit = (r: OutsourcingRecord) => {
    setEditing(r); setFormError("");
    form.setFieldsValue({
      occurredDate: r.occurredDate, occurredTime: r.occurredTime ?? "", model: r.model, taskType: r.taskType,
      summary: r.summary, source: r.source, status: r.status, result: r.result,
      newSession: r.newSession === null ? "unknown" : r.newSession ? "yes" : "no",
    });
    setModalOpen(true);
  };

  return (
    <div className="space-y-4">
      <Card styles={{ body: { padding: 14 } }}>
        <div className="grid grid-cols-3 gap-2">
          <Select aria-label="按模型筛选" value={modelFilter} onChange={setModelFilter} className="w-full"
            options={[{ value: "all", label: "全部模型" }, ...MODELS.map((m) => ({ value: m.key, label: m.name }))]} />
          <Select aria-label="按类型筛选" value={typeFilter} onChange={setTypeFilter} className="w-full"
            options={[{ value: "all", label: "全部类型" }, ...TASK_TYPES.map((t) => ({ value: t, label: t }))]} />
          <Select aria-label="按状态筛选" value={statusFilter} onChange={setStatusFilter} className="w-full"
            options={[{ value: "all", label: "全部状态" }, ...STATUSES.map((s) => ({ value: s, label: s }))]} />
        </div>
        <Button type="primary" icon={<Plus size={16} />} className="mt-3 w-full" onClick={openAdd}>登记一条外包</Button>
        {formError && !modalOpen && <p role="alert" className="mt-2 text-sm text-[#f87171]">{formError}</p>}
      </Card>

      <Card title={`记录（${filtered.length} 条）`} styles={{ body: { padding: 8 } }}>
        {filtered.length === 0
          ? <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={records.length === 0 ? "还没有登记记录" : "这个筛选下没有记录"} />
          : filtered.map((r) => (
            <RecordRow key={r.id} record={r} actions={(
              <div className="flex shrink-0 flex-col gap-1">
                <Button type="text" size="small" aria-label={`编辑：${r.summary}`} icon={<Pencil size={15} />} onClick={() => openEdit(r)} />
                <Popconfirm title="删掉这条记录？" okText="删除" cancelText="取消" onConfirm={() => remove.mutate(r.id)}>
                  <Button type="text" size="small" danger aria-label={`删除：${r.summary}`} icon={<Trash2 size={15} />} />
                </Popconfirm>
              </div>
            )} />
          ))}
      </Card>

      <Modal title={editing ? "编辑记录" : "登记一条外包"} open={modalOpen} onCancel={() => setModalOpen(false)}
        onOk={() => form.validateFields().then((v) => save.mutate(v)).catch(() => {})}
        okText="保存" cancelText="取消" confirmLoading={save.isPending} destroyOnClose>
        <Form form={form} layout="vertical" className="pt-2">
          <div className="grid grid-cols-2 gap-3">
            <Form.Item label="日期" name="occurredDate" rules={[{ required: true, message: "选一下日期" }]}>
              <Input type="date" aria-label="日期" />
            </Form.Item>
            <Form.Item label="时间（可空）" name="occurredTime">
              <Input type="time" aria-label="时间" />
            </Form.Item>
            <Form.Item label="模型" name="model" rules={[{ required: true }]}>
              <Select aria-label="模型" options={MODELS.map((m) => ({ value: m.key, label: m.name }))} />
            </Form.Item>
            <Form.Item label="任务类型" name="taskType" rules={[{ required: true }]}>
              <Select aria-label="任务类型" options={TASK_TYPES.map((t) => ({ value: t, label: t }))} />
            </Form.Item>
            <Form.Item label="状态" name="status" rules={[{ required: true }]}>
              <Select aria-label="状态" options={STATUSES.map((s) => ({ value: s, label: s }))} />
            </Form.Item>
            <Form.Item label="是否新开会话" name="newSession">
              <Select aria-label="是否新开会话" options={[
                { value: "yes", label: "是，新开的" }, { value: "no", label: "否，旧会话" }, { value: "unknown", label: "未登记" },
              ]} />
            </Form.Item>
          </div>
          <Form.Item label="任务简述" name="summary" rules={[{ required: true, message: "写一句干了什么" }]}>
            <Input.TextArea rows={2} maxLength={500} placeholder="如：演示：批量识别截图提取文字" aria-label="任务简述" />
          </Form.Item>
          <Form.Item label="来源会话 / 定时任务" name="source">
            <Input maxLength={200} placeholder="如：演示会话" aria-label="来源会话或定时任务" />
          </Form.Item>
          <Form.Item label="结果简述" name="result">
            <Input.TextArea rows={2} maxLength={1000} placeholder="如：演示结果：结论已带回，验收通过" aria-label="结果简述" />
          </Form.Item>
          {formError && <p role="alert" className="text-sm text-[#f87171]">{formError}</p>}
        </Form>
      </Modal>
    </div>
  );
}

function ModelsView({ records }: { records: OutsourcingRecord[] }) {
  return (
    <div className="space-y-4">
      {MODELS.map((m) => {
        const mine = records.filter((r) => r.model === m.key);
        const last = mine[0];
        const r = rateOf(mine);
        const types = TASK_TYPES.map((t) => ({ t, n: mine.filter((x) => x.taskType === t).length })).filter((x) => x.n > 0);
        return (
          <Card key={m.key} styles={{ body: { padding: 18 } }}>
            <div className="flex items-center gap-3">
              <span className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl text-sm font-bold text-white" style={{ background: m.color }}>{m.short}</span>
              <div className="min-w-0">
                <div className="text-base font-semibold">{m.name}</div>
                <div className="text-xs text-[var(--dim)]">{m.channel}</div>
              </div>
            </div>
            <p className="mt-3 text-sm leading-6"><span className="text-[var(--dim)]">分工：</span>{m.role}</p>
            <div className="mt-4 grid grid-cols-3 text-center">
              <div>
                <div className="num text-2xl font-bold">{mine.length}</div>
                <div className="mt-0.5 text-xs text-[var(--dim)]">累计任务</div>
              </div>
              <div>
                <div className="num text-2xl font-bold">{r === null ? "—" : `${r}%`}</div>
                <div className="mt-0.5 text-xs text-[var(--dim)]">完成率</div>
              </div>
              <div>
                <div className="num text-base font-bold leading-8">{last ? last.occurredDate.slice(5) : "未登记"}</div>
                <div className="mt-0.5 text-xs text-[var(--dim)]">最近一次使用</div>
              </div>
            </div>
            {types.length > 0 && (
              <div className="mt-4 flex flex-wrap gap-1.5">
                {types.map((x) => <Tag key={x.t} className="!mr-0">{x.t} × {x.n}</Tag>)}
              </div>
            )}
            {last && <p className="mt-3 text-xs leading-5 text-[var(--dim)]">最近：{last.summary}（{last.status}）</p>}
          </Card>
        );
      })}
    </div>
  );
}
