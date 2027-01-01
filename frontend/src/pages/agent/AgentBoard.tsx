import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Card, Empty, Form, Input, Modal, Popconfirm, Segmented, Tag, message } from "antd";
import { Bot, GitBranch, History, Pencil, Plus, Send, Trash2, Wrench } from "lucide-react";
import {
  api,
  type AgentApplication,
  type AgentMode,
  type AgentRun,
  type ApplicationPayload,
  type AskResult,
} from "./api";
import "./agent.css";

type AskMode = AgentMode | "compare";

const KIND_META: Record<string, { label: string; color: string }> = {
  model: { label: "模型决策", color: "#8b5cf6" },
  tool: { label: "工具执行", color: "#f08c00" },
  final: { label: "生成答复", color: "#00a854" },
};

function formatTime(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  return d.toLocaleString("zh-CN", { hour12: false });
}

/** 一次运行的答复 + trace 时间线（单模式与双模式对比共用）。 */
function RunView({ run }: { run: AgentRun }) {
  return (
    <div className="min-w-0">
      <div className="mb-2 flex flex-wrap items-center gap-2">
        <Tag color={run.mode === "graph" ? "cyan" : "purple"}>
          {run.mode === "graph" ? "graph 图式 Agent" : "plain 普通 ChatClient"}
        </Tag>
        <span className="text-xs text-[var(--dim)]">
          工具调用 <span className="num">{run.toolCalls}</span> 次
          {run.matchedCompany ? ` · 命中「${run.matchedCompany}」` : ""}
        </span>
      </div>
      <p className="mb-3 rounded-lg bg-[var(--ag-surface2)] p-3 text-sm leading-relaxed">
        {run.answer}
      </p>
      <div className="agent-trace">
        {run.trace.map((step) => {
          const meta = KIND_META[step.kind] ?? KIND_META.model!;
          return (
            <div key={step.step} className="agent-trace-step">
              <span className="agent-trace-dot" style={{ background: meta.color }} />
              <p className="text-sm font-medium">
                <span className="num mr-1 text-[var(--dim)]">{step.step}.</span>
                {step.title}
                <span className="ml-2 text-xs" style={{ color: meta.color }}>
                  {meta.label}
                </span>
              </p>
              <p className="mt-0.5 break-words text-sm text-[var(--dim)]">{step.detail}</p>
            </div>
          );
        })}
      </div>
    </div>
  );
}

/**
 * 智能代理：实验版 Spring AI Agent + ScriptedChatModel 离线脚本模型。
 * 对照 graph（ModelGraphAgent/ToolCallLoop 显式节点）与 plain（普通 ChatClient）
 * 两种模式；无真实 LLM、无 API Key，工具真实查后端 MySQL。
 */
export function AgentBoard() {
  const queryClient = useQueryClient();
  const [question, setQuestion] = useState("示例金融科技投递到哪一步了？");
  const [askMode, setAskMode] = useState<AskMode>("compare");
  const [results, setResults] = useState<AskResult[]>([]);
  const [asking, setAsking] = useState(false);
  const [editing, setEditing] = useState<AgentApplication | null>(null);
  const [creating, setCreating] = useState(false);
  const [form] = Form.useForm<ApplicationPayload>();

  const overviewQuery = useQuery({ queryKey: ["agent-overview"], queryFn: api.getOverview });
  const applicationsQuery = useQuery({
    queryKey: ["agent-applications"],
    queryFn: api.listApplications,
  });
  const runsQuery = useQuery({ queryKey: ["agent-runs"], queryFn: () => api.listRuns(50) });

  const overview = overviewQuery.data;
  const applications = applicationsQuery.data?.applications ?? [];
  const runs = runsQuery.data?.runs ?? [];

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ["agent-overview"] });
    queryClient.invalidateQueries({ queryKey: ["agent-applications"] });
    queryClient.invalidateQueries({ queryKey: ["agent-runs"] });
  };

  const onAsk = async () => {
    const q = question.trim();
    if (!q) {
      message.warning("先输入问题");
      return;
    }
    setAsking(true);
    try {
      if (askMode === "compare") {
        const graph = await api.ask(q, "graph");
        const plain = await api.ask(q, "plain");
        setResults([graph, plain]);
      } else {
        setResults([await api.ask(q, askMode)]);
      }
      invalidate();
    } catch (e) {
      message.error(e instanceof Error ? e.message : "提问失败");
    } finally {
      setAsking(false);
    }
  };

  const saveMutation = useMutation({
    mutationFn: (values: ApplicationPayload) =>
      editing
        ? api.updateApplication({ id: editing.id, ...values })
        : api.addApplication(values),
    onSuccess: () => {
      message.success(editing ? "已保存" : "已新增");
      setEditing(null);
      setCreating(false);
      form.resetFields();
      invalidate();
    },
    onError: (e) => message.error(e instanceof Error ? e.message : "保存失败"),
  });

  const deleteApplicationMutation = useMutation({
    mutationFn: (id: number) => api.deleteApplication(id),
    onSuccess: () => {
      message.success("已删除");
      invalidate();
    },
    onError: (e) => message.error(e instanceof Error ? e.message : "删除失败"),
  });

  const deleteRunMutation = useMutation({
    mutationFn: (id: number) => api.deleteRun(id),
    onSuccess: () => {
      message.success("已删除运行记录");
      invalidate();
    },
    onError: (e) => message.error(e instanceof Error ? e.message : "删除失败"),
  });

  const presetQuestions = [
    ...applications.slice(0, 3).map((a) => `${a.company}投递到哪一步了？`),
    "全部投递有哪些？",
  ];

  const stats: { label: string; value: number | undefined }[] = [
    { label: "投递数", value: overview?.applicationCount },
    { label: "运行数", value: overview?.runCount },
    { label: "工具调用", value: overview?.totalToolCalls },
    { label: "graph 次数", value: overview?.graphRuns },
    { label: "plain 次数", value: overview?.plainRuns },
    { label: "命中公司", value: overview?.matchedRuns },
  ];

  const loading = overviewQuery.isPending || applicationsQuery.isPending || runsQuery.isPending;
  const error = overviewQuery.error ?? applicationsQuery.error ?? runsQuery.error;

  return (
    <div className="agent-board">
      <main className="mx-auto w-full max-w-5xl px-4 pb-10 pt-5">
        <header className="mb-4">
          <h1 className="flex items-center gap-2 text-xl font-bold">
            <Bot size={22} /> 智能代理
          </h1>
          <p className="mt-1 text-sm text-[var(--dim)]">
            实验版 ModelGraphAgent/ToolCallLoop + ScriptedChatModel：问投递进度，脚本编排工具调用，工具真实查库。
          </p>
          <p className="mt-1 text-xs text-[var(--dim)]">
            诚实边界：已接入实验性 Spring AI Agent 0.8.1（Spring Boot 4.2.1 + Spring AI 2.1.1），
            但模型是离线 ScriptedChatModel 脚本，不是真实 LLM，无 API Key、不联网，实验版 API 可能变化。
          </p>
        </header>

        {loading && <p className="py-16 text-center text-sm text-[var(--dim)]">加载中…</p>}
        {error && !loading && (
          <Card className="mt-8 text-center">
            <p className="text-sm">数据加载失败</p>
            <p className="mt-1 text-xs text-[var(--dim)]">
              {error instanceof Error ? error.message : "请确认后端已启动"}
            </p>
          </Card>
        )}

        {!loading && !error && (
          <>
            <section aria-label="统计" className="mb-4 grid grid-cols-2 gap-2 sm:grid-cols-3 lg:grid-cols-6">
              {stats.map((s) => (
                <Card key={s.label} size="small" className="text-center">
                  <p className="num text-2xl font-bold">{s.value ?? "-"}</p>
                  <p className="mt-0.5 text-xs text-[var(--dim)]">{s.label}</p>
                </Card>
              ))}
            </section>

            <Card className="mb-4" title="提问">
              <div className="mb-3 flex flex-wrap gap-2">
                {presetQuestions.map((q) => (
                  <button key={q} type="button" className="agent-chip" onClick={() => setQuestion(q)}>
                    {q}
                  </button>
                ))}
              </div>
              <div className="flex flex-col gap-2 sm:flex-row">
                <Input
                  value={question}
                  onChange={(e) => setQuestion(e.target.value)}
                  onPressEnter={onAsk}
                  placeholder="例如：示例金融科技投递到哪一步了？"
                  maxLength={500}
                  className="min-w-0 flex-1"
                />
                <Segmented
                  value={askMode}
                  onChange={(v) => setAskMode(v as AskMode)}
                  options={[
                    { label: "graph", value: "graph" },
                    { label: "plain", value: "plain" },
                    { label: "双模式对比", value: "compare" },
                  ]}
                />
                <Button type="primary" icon={<Send size={16} />} loading={asking} onClick={onAsk}>
                  提问
                </Button>
              </div>
              {results.length > 0 && (
                <div
                  className={`mt-4 grid gap-4 ${results.length > 1 ? "md:grid-cols-2" : "grid-cols-1"}`}
                >
                  {results.map((r) => (
                    <RunView key={r.run.id} run={r.run} />
                  ))}
                </div>
              )}
            </Card>

            <Card
              className="mb-4"
              title="投递列表"
              extra={
                <Button
                  size="small"
                  icon={<Plus size={14} />}
                  onClick={() => {
                    setCreating(true);
                    form.resetFields();
                  }}
                >
                  新增投递
                </Button>
              }
            >
              {applications.length === 0 ? (
                <Empty description="暂无投递记录" />
              ) : (
                applications.map((a) => (
                  <div key={a.id} className="agent-row items-start">
                    <div className="min-w-0 flex-1">
                      <p className="text-sm font-medium">
                        {a.company}
                        <span className="ml-2 font-normal text-[var(--dim)]">{a.role}</span>
                      </p>
                      <p className="mt-0.5 text-sm text-[var(--dim)]">
                        状态：{a.status}
                        {a.nextStep ? ` · 下一步：${a.nextStep}` : ""}
                      </p>
                    </div>
                    <Button
                      size="small"
                      type="text"
                      aria-label={`编辑 ${a.company}`}
                      icon={<Pencil size={14} />}
                      onClick={() => {
                        setEditing(a);
                        form.setFieldsValue({
                          company: a.company,
                          role: a.role,
                          status: a.status,
                          nextStep: a.nextStep,
                        });
                      }}
                    />
                    <Popconfirm
                      title={`删除「${a.company}」这条投递？`}
                      onConfirm={() => deleteApplicationMutation.mutate(a.id)}
                    >
                      <Button
                        size="small"
                        type="text"
                        danger
                        aria-label={`删除 ${a.company}`}
                        icon={<Trash2 size={14} />}
                      />
                    </Popconfirm>
                  </div>
                ))
              )}
            </Card>

            <div className="mb-4 grid gap-4 lg:grid-cols-2">
              <Card
                title={
                  <span className="flex items-center gap-2">
                    <GitBranch size={16} /> 架构对照
                  </span>
                }
              >
                {(overview?.modes ?? []).map((m) => (
                  <div key={m.mode} className="mb-3 last:mb-0">
                    <p className="text-sm font-medium">{m.title}</p>
                    <p className="mt-0.5 text-sm leading-relaxed text-[var(--dim)]">{m.description}</p>
                  </div>
                ))}
                <p className="mt-3 text-xs leading-relaxed text-[var(--dim)]">
                  两种模式答复内容等价，区别在可观测性：graph 的每一步是显式节点，可在节点间挂检查点、
                  人工确认与重试；plain 的循环在客户端内部，外部只能看到最终答复。
                </p>
              </Card>
              <Card
                title={
                  <span className="flex items-center gap-2">
                    <Wrench size={16} /> 工具清单
                  </span>
                }
              >
                {(overview?.tools ?? []).map((t) => (
                  <div key={t.name} className="mb-3 last:mb-0">
                    <p className="font-mono text-sm font-medium">{t.name}</p>
                    <p className="mt-0.5 text-sm text-[var(--dim)]">{t.description}</p>
                    <p className="mt-0.5 text-xs text-[var(--dim)]">参数：{t.parameters}</p>
                  </div>
                ))}
              </Card>
            </div>

            <Card
              title={
                <span className="flex items-center gap-2">
                  <History size={16} /> 运行历史
                </span>
              }
            >
              {runs.length === 0 ? (
                <Empty description="暂无运行记录" />
              ) : (
                runs.slice(0, 10).map((r) => (
                  <div key={r.id} className="agent-row items-start">
                    <div className="min-w-0 flex-1">
                      <p className="break-words text-sm">
                        <Tag color={r.mode === "graph" ? "cyan" : "purple"}>{r.mode}</Tag>
                        {r.question}
                      </p>
                      <p className="mt-0.5 break-words text-sm text-[var(--dim)]">{r.answer}</p>
                      <p className="num mt-0.5 text-xs text-[var(--dim)]">
                        {formatTime(r.createdAt)} · 工具调用 {r.toolCalls} 次
                        {r.matchedCompany ? ` · 命中「${r.matchedCompany}」` : ""}
                      </p>
                    </div>
                    <Popconfirm
                      title="删除这条运行记录？"
                      onConfirm={() => deleteRunMutation.mutate(r.id)}
                    >
                      <Button
                        size="small"
                        type="text"
                        danger
                        aria-label={`删除运行记录 ${r.id}`}
                        icon={<Trash2 size={14} />}
                      />
                    </Popconfirm>
                  </div>
                ))
              )}
            </Card>
          </>
        )}

        <Modal
          title={editing ? "编辑投递" : "新增投递"}
          open={creating || editing !== null}
          onCancel={() => {
            setCreating(false);
            setEditing(null);
          }}
          onOk={() => form.submit()}
          confirmLoading={saveMutation.isPending}
          okText="保存"
          cancelText="取消"
        >
          <Form
            form={form}
            layout="vertical"
            onFinish={(values) => saveMutation.mutate({ ...values, nextStep: values.nextStep ?? "" })}
          >
            <Form.Item
              name="company"
              label="公司"
              rules={[{ required: true, message: "公司必填" }, { max: 100, message: "不超过 100 字" }]}
            >
              <Input placeholder="例如：示例金融科技" />
            </Form.Item>
            <Form.Item
              name="role"
              label="岗位"
              rules={[{ required: true, message: "岗位必填" }, { max: 100, message: "不超过 100 字" }]}
            >
              <Input placeholder="例如：Java 后端开发" />
            </Form.Item>
            <Form.Item
              name="status"
              label="状态"
              rules={[{ required: true, message: "状态必填" }, { max: 100, message: "不超过 100 字" }]}
            >
              <Input placeholder="例如：一面已通过" />
            </Form.Item>
            <Form.Item name="nextStep" label="下一步" rules={[{ max: 500, message: "不超过 500 字" }]}>
              <Input.TextArea rows={2} placeholder="例如：等待二面时间通知（演示）" />
            </Form.Item>
          </Form>
        </Modal>
      </main>
    </div>
  );
}
