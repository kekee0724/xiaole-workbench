import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Button, Empty, Input, Modal, Select, Space, Table, Tabs, Tag, Typography, message,
} from "antd";
import {
  CheckOutlined, ClockCircleOutlined, CloseOutlined,
  PlayCircleOutlined, ReloadOutlined, SwapOutlined,
} from "@ant-design/icons";
import {
  api, type EvaluateResult, type EventItem, type InstanceItem,
  type LogItem, type NodeSpec, type RuleItem, type TaskItem,
} from "./api";
import "./ruleflow.css";

const { Text, Paragraph } = Typography;

function fmtTime(value?: string | null) {
  if (!value) return "-";
  return value.replace("T", " ").slice(0, 19);
}

function fmtVal(value: unknown) {
  if (value === null || value === undefined || value === "") return "∅";
  if (typeof value === "object") return JSON.stringify(value);
  return String(value);
}

function ExplainList({ explanations }: { explanations: LogItem["explanations"] }) {
  if (!explanations.length) return <div className="rf-dim">无条件表达式</div>;
  return (
    <div className="rf-explain">
      {explanations.map((e, idx) => (
        <div className="rf-explain-row" key={idx}>
          <Tag color={e.passed ? "cyan" : "red"}>{e.passed ? "PASS" : "FAIL"}</Tag>
          <span className="rf-mono">{e.field}</span>
          <span>{e.operator}</span>
          <span className="rf-mono">期望={fmtVal(e.expected)}</span>
          <span className="rf-mono">实际={fmtVal(e.actual)}</span>
          <span className={e.passed ? "rf-pass" : "rf-fail"}>{e.note}</span>
        </div>
      ))}
    </div>
  );
}

function RuleCards({
  rules, onTry,
}: {
  rules: RuleItem[];
  onTry: (code: string) => void;
}) {
  return (
    <div className="rf-rule-grid">
      {rules.map((r) => {
        const active = r.versions.find((v) => v.status === "ACTIVE");
        return (
          <div className="rf-rule-card" key={r.id}>
            <div className="rf-rule-head">
              <span className="rf-rule-name">{r.name}</span>
              <Space size={4}>
                <Tag color="cyan">{r.category}</Tag>
                <Tag color={r.activeVersion > 0 ? "green" : "default"}>
                  {r.activeVersion > 0 ? `v${r.activeVersion} 生效` : "未发布"}
                </Tag>
              </Space>
            </div>
            <div className="rf-code">{r.code} · priority={active?.priority ?? "-"} · {r.conflictStrategy}</div>
            <Paragraph className="rf-dim" style={{ margin: "5px 0 4px", fontSize: 11 }}>
              {r.description}
            </Paragraph>
            <div className="rf-mono" style={{ color: "#9bd7e8", wordBreak: "break-all" }}>
              {active?.conditionsJson}
            </div>
            <div className="rf-mono" style={{ color: "#fcd34d", wordBreak: "break-all", marginTop: 3 }}>
              {active?.actionsJson}
            </div>
            <div className="rf-dim" style={{ marginTop: 5 }}>
              版本：{r.versions.map((v) => `${v.versionNo}(${v.status})`).join(" / ")}
            </div>
            <Button
              size="small"
              type="link"
              icon={<PlayCircleOutlined />}
              onClick={() => onTry(r.code)}
              style={{ padding: "2px 0", marginTop: 2 }}
            >
              试运行此规则
            </Button>
          </div>
        );
      })}
    </div>
  );
}

function FlowChart({ nodes, tasks, instance }: {
  nodes: NodeSpec[];
  tasks: TaskItem[];
  instance: InstanceItem;
}) {
  const approvalTasks = tasks.filter((t) => t.nodeKey !== "start" && t.nodeKey !== "end");
  return (
    <div className="rf-node-chain">
      {nodes.map((node, idx) => {
        const nodeTasks = approvalTasks.filter((t) => t.nodeKey === node.key);
        const allApproved = nodeTasks.length > 0 && nodeTasks.every((t) => t.status === "APPROVED");
        const hasRejected = nodeTasks.some((t) => t.status === "REJECTED");
        const active = instance.status === "RUNNING" && instance.currentNodeKey === node.key;
        const cls = hasRejected || instance.status === "REJECTED"
          ? "rf-node-reject"
          : allApproved || node.type === "END" && instance.status === "APPROVED"
            ? "rf-node-done"
            : active ? "rf-node-active" : "";
        return (
          <div key={`${node.key}-${idx}`} style={{ display: "flex", alignItems: "center", gap: 6 }}>
            {idx > 0 && <span className="rf-arrow">→</span>}
            <div className={`rf-node ${cls}`}>
              <Text strong style={{ fontSize: 12, color: "var(--text)" }}>{node.name}</Text>
              <Text className="rf-dim">{node.type === "APPROVAL" ? node.approveMode : node.type}</Text>
              {nodeTasks.length > 0 && (
                <Text className="rf-dim">
                  {nodeTasks.map((t) => `${t.assignee}:${t.status}`).join(" / ")}
                </Text>
              )}
            </div>
          </div>
        );
      })}
    </div>
  );
}

function ActionModal({
  open, action, task, onClose, onConfirm,
}: {
  open: boolean;
  action: string;
  task: TaskItem | null;
  onClose: () => void;
  onConfirm: (body: Record<string, unknown>) => void;
}) {
  const [comment, setComment] = useState("");
  const [assignee, setAssignee] = useState("demo-employee-02");
  const title = action === "approve" ? "通过任务" : action === "reject" ? "驳回任务" : action === "transfer" ? "转办任务" : "催办任务";
  return (
    <Modal
      open={open}
      title={`${title} #${task?.id ?? ""}`}
      onCancel={onClose}
      onOk={() => {
        onConfirm({
          actor: "demo-director-01",
          comment,
          idempotencyKey: `ui-${action}-${task?.id}-${Date.now()}`,
          expectedVersion: task?.version,
          ...(action === "transfer" ? { toAssignee: assignee } : {}),
        });
        setComment("");
      }}
      okText="确认提交"
    >
      <Paragraph className="rf-dim">
        节点：{task?.nodeName} · 处理人：{task?.assignee} · 模式：{task?.approveMode}
      </Paragraph>
      {action === "transfer" && (
        <Space direction="vertical" style={{ width: "100%", marginBottom: 8 }}>
          <Text className="rf-dim">转办给</Text>
          <Input value={assignee} onChange={(e) => setAssignee(e.target.value)} placeholder="demo-employee-02" />
        </Space>
      )}
      <Space direction="vertical" style={{ width: "100%" }}>
        <Text className="rf-dim">审批意见</Text>
        <Input.TextArea
          rows={3}
          value={comment}
          onChange={(e) => setComment(e.target.value)}
          placeholder={action === "reject" ? "填写驳回原因" : "填写处理意见"}
        />
      </Space>
    </Modal>
  );
}

const LINK_SCENARIOS = [
  { type: "knowledge_publish", label: "知识库发布审批", rule: "knowledge_publish_gate", route: "#/knowledge", flow: "INDEXED → 规则门控 → 审核 → 回调 PUBLISHED / REJECTED" },
  { type: "lottery_claim_small", label: "抽奖小额领奖", rule: "lottery_claim_threshold", route: "#/lottery", flow: "won → 阈值规则判定 small → 主管一签 → 回调结果备注" },
  { type: "lottery_claim_large", label: "抽奖大额会签", rule: "lottery_claim_threshold", route: "#/lottery", flow: "won → 阈值规则判定 large → 主管+财务会签 → 回调结果备注" },
  { type: "lottery_duplicate_intercept", label: "重复参与拦截", rule: "lottery_duplicate_entry", route: "#/lottery", flow: "同平台+同活动重复登记 → 规则 INTERCEPT → 拒绝并返回原因" },
  { type: "executive_overdue_remind", label: "总裁任务超时催办", rule: "executive_task_overdue", route: "#/executive", flow: "超时>=60min → 规则 ROUTE(REMIND) → 催办扫描 → 回调更新催办标记" },
];

function LinkagePanel({ allEvents, allLogs }: { allEvents: EventItem[]; allLogs: LogItem[] }) {
  return (
    <div className="rf-link-row">
      {LINK_SCENARIOS.map((s) => {
        const scenarioEvents = allEvents.filter((e: EventItem) => e.eventType === s.type);
        const relatedLogs = allLogs.filter((l) => l.ruleCode === s.rule).slice(0, 2);
        return (
          <div className={`rf-link-card ${s.type.includes("reject") || s.type.includes("intercept") ? "rf-reject" : ""}`} key={s.type}>
            <div style={{ display: "flex", justifyContent: "space-between", gap: 6 }}>
              <Text strong>{s.label}</Text>
              <a href={s.route} className="rf-code">{s.route}</a>
            </div>
            <div className="rf-flow-line">触发规则：<span className="rf-code">{s.rule}</span></div>
            <div className="rf-flow-line">流转链：{s.flow}</div>
            {scenarioEvents.slice(0, 2).map((e) => (
              <div key={e.id} style={{ marginTop: 6, borderTop: "1px dashed #1e3a55", paddingTop: 5 }}>
                <Space size={4} wrap>
                  <Tag color={e.status === "CALLBACK_OK" ? "green" : e.status === "CALLBACK_REJECTED" ? "red" : e.status === "INTERCEPTED" ? "gold" : "cyan"}>
                    {e.status}
                  </Tag>
                  <span className="rf-mono">{e.businessType}#{e.businessId}</span>
                </Space>
                <div className="rf-dim" style={{ marginTop: 2 }}>{e.resultNote}</div>
              </div>
            ))}
            {relatedLogs.length > 0 && (
              <div className="rf-dim" style={{ marginTop: 5 }}>
                命中日志：{relatedLogs.map((l) => `#${l.id}(${l.matched ? "命中" : "未命中"} v${l.versionNo})`).join(" / ")}
              </div>
            )}
          </div>
        );
      })}
      {(() => {
        const sensitiveLogs = allLogs.filter((l) => l.ruleCode === "knowledge_sensitive_access" && l.matched).slice(0, 2);
        return (
          <div className="rf-link-card rf-block">
            <div style={{ display: "flex", justifyContent: "space-between", gap: 6 }}>
              <Text strong>敏感文档检索拦截</Text>
              <a href="#/knowledge" className="rf-code">#/knowledge</a>
            </div>
            <div className="rf-flow-line">触发规则：<span className="rf-code">knowledge_sensitive_access</span></div>
            <div className="rf-flow-line">流转链：public 检索 → 规则 INTERCEPT → 打分前过滤并落命中日志；restricted 可见</div>
            {sensitiveLogs.map((l) => (
              <div key={l.id} style={{ marginTop: 6, borderTop: "1px dashed #1e3a55", paddingTop: 5 }}>
                <Tag color="gold">#{l.id} 命中 v{l.versionNo}</Tag>
                <div className="rf-dim">{l.reason}</div>
                <ExplainList explanations={l.explanations} />
              </div>
            ))}
          </div>
        );
      })()}
    </div>
  );
}

export function RuleflowBoard() {
  const queryClient = useQueryClient();
  const [activeTab, setActiveTab] = useState("overview");
  const [tryCode, setTryCode] = useState<string | undefined>(undefined);
  const [tryFields, setTryFields] = useState('{"prizeValue": 320, "platform": "weibo", "overdueMinutes": 90, "status": "blocked"}');
  const [tryResult, setTryResult] = useState<EvaluateResult | null>(null);
  const [selectedInstance, setSelectedInstance] = useState<number | null>(null);
  const [modalTask, setModalTask] = useState<TaskItem | null>(null);
  const [modalAction, setModalAction] = useState<string>("");

  const { data: overview, isLoading } = useQuery({ queryKey: ["ruleflow", "overview"], queryFn: api.overview });
  const { data: logs } = useQuery({ queryKey: ["ruleflow", "logs"], queryFn: () => api.logs({ limit: 80 }) });
  const { data: instances } = useQuery({ queryKey: ["ruleflow", "instances"], queryFn: () => api.instances() });
  const { data: tasks } = useQuery({ queryKey: ["ruleflow", "tasks"], queryFn: () => api.tasks() });
  const { data: events } = useQuery({ queryKey: ["ruleflow", "events"], queryFn: () => api.events(60) });
  const { data: detail } = useQuery({
    queryKey: ["ruleflow", "instance", selectedInstance],
    queryFn: () => api.instanceDetail(selectedInstance!),
    enabled: selectedInstance != null,
  });

  const refresh = () => {
    queryClient.invalidateQueries({ queryKey: ["ruleflow"] });
  };

  const evaluateMutation = useMutation({
    mutationFn: api.evaluate,
    onSuccess: (result) => {
      setTryResult(result);
      refresh();
      message.success(`执行完成：${result.outcomes.length} 条规则结果已落日志`);
    },
    onError: (e: Error) => message.error(e.message),
  });

  const actMutation = useMutation({
    mutationFn: ({ id, action, body }: { id: number; action: string; body: Record<string, unknown> }) =>
      api.act(id, action as "approve" | "reject" | "transfer" | "remind", body),
    onSuccess: () => {
      setModalTask(null);
      setModalAction("");
      refresh();
      message.success("操作成功，流程状态已更新");
    },
    onError: (e: Error) => message.error(e.message),
  });

  const scanMutation = useMutation({
    mutationFn: api.scanTimeouts,
    onSuccess: (r) => {
      refresh();
      message.info(r.message);
    },
    onError: (e: Error) => message.error(e.message),
  });

  const openAction = (task: TaskItem, action: string) => {
    if (action === "remind") {
      actMutation.mutate({ id: task.id, action, body: { actor: "demo-director-01" } });
      return;
    }
    setModalTask(task);
    setModalAction(action);
  };

  const runEvaluate = () => {
    let fields: Record<string, unknown>;
    try {
      fields = JSON.parse(tryFields) as Record<string, unknown>;
    } catch {
      message.error("业务字段必须是合法 JSON 对象");
      return;
    }
    evaluateMutation.mutate({ ruleCode: tryCode, businessType: "ruleflow_demo", businessId: "demo-try", fields });
  };

  const rules = overview?.rules ?? [];
  const allLogs = logs ?? [];
  const allEvents = events ?? [];
  const allInstances = instances ?? [];
  const allTasks = tasks ?? [];
  const pendingTasks = allTasks.filter((t) => t.status === "PENDING");
  const currentDetail = detail;

  const logColumns = [
    { title: "ID / 时间", key: "id", width: 150, render: (_: unknown, l: LogItem) => <div><b>#{l.id}</b><div className="rf-dim">{fmtTime(l.createdAt)}</div></div> },
    { title: "规则 / 版本", key: "rule", width: 180, render: (_: unknown, l: LogItem) => <div><span className="rf-code">{l.ruleCode}</span><div className="rf-dim">v{l.versionNo} · {l.conflictStrategy}</div></div> },
    {
      title: "命中", dataIndex: "matched", width: 80,
      render: (m: boolean) => <Tag color={m ? "green" : "default"}>{m ? "命中" : "未命中"}</Tag>,
    },
    { title: "命中解释", dataIndex: "reason", key: "reason", render: (r: string, l: LogItem) => (
      <div>
        <div style={{ fontSize: 12, color: "var(--text)" }}>{r}</div>
        <ExplainList explanations={l.explanations} />
      </div>
    ) },
    { title: "动作", key: "actions", width: 180, render: (_: unknown, l: LogItem) =>
      l.actions.map((a, i) => <Tag key={i} color={a.type === "INTERCEPT" ? "red" : "gold"}>{a.type}:{fmtVal(a.value)}</Tag>),
    },
  ];

  const historyColumns = [
    { title: "时间", dataIndex: "createdAt", key: "createdAt", width: 150, render: (v: string) => fmtTime(v) },
    { title: "动作", dataIndex: "action", key: "action", width: 150, render: (v: string) => <Tag color={v === "REJECT" ? "red" : v === "APPROVE" ? "green" : "cyan"}>{v}</Tag> },
    { title: "处理人", dataIndex: "actor", key: "actor", width: 130 },
    { title: "意见", dataIndex: "comment", key: "comment" },
  ];

  return (
    <div className="rf-root">
      <div className="rf-header">
        <div>
          <h2 className="rf-title">规则引擎与流程引擎</h2>
          <div className="rf-dim">规则回答「这件事该怎么判」，流程回答「这件事走到哪一步了」 · 与知识库 / 抽奖 / 总裁看板真实联动</div>
        </div>
        <Button size="small" icon={<ReloadOutlined />} onClick={refresh}>刷新</Button>
      </div>

      <div className="rf-stats">
        <div className="rf-stat"><div className="rf-stat-value">{overview?.ruleCount ?? "-"}</div><div className="rf-stat-label">规则定义</div></div>
        <div className="rf-stat"><div className="rf-stat-value">{overview?.logCount ?? "-"}</div><div className="rf-stat-label">可解释命中日志</div></div>
        <div className="rf-stat"><div className="rf-stat-value">{overview?.workflowDefinitionCount ?? "-"}</div><div className="rf-stat-label">流程定义</div></div>
        <div className="rf-stat"><div className="rf-stat-value">{overview?.instanceCount ?? "-"}</div><div className="rf-stat-label">流程实例</div></div>
        <div className="rf-stat"><div className="rf-stat-value">{overview?.pendingTaskCount ?? "-"}</div><div className="rf-stat-label">待办任务</div></div>
        <div className="rf-stat"><div className="rf-stat-value">{overview?.eventCount ?? "-"}</div><div className="rf-stat-label">业务联动事件</div></div>
      </div>

      <Tabs
        activeKey={activeTab}
        onChange={setActiveTab}
        size="small"
        items={[
          {
            key: "overview",
            label: "总览",
            children: (
              <>
                <div className="rf-card">
                  <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 8, flexWrap: "wrap", marginBottom: 4 }}>
                    <Text strong>规则决策表（{rules.length} 条，点击「规则与决策表」试运行）</Text>
                    <Button size="small" type="link" onClick={() => setActiveTab("rules")}>查看全部与试运行 →</Button>
                  </div>
                  <RuleCards rules={rules.slice(0, 2)} onTry={(code) => { setTryCode(code); setActiveTab("rules"); }} />
                </div>
                <div className="rf-card">
                  <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 8, flexWrap: "wrap" }}>
                    <Text strong>流程流转图（节点状态着色）</Text>
                    <Space size={6} wrap>
                      <Select
                        size="small"
                        style={{ minWidth: 260 }}
                        value={selectedInstance ?? allInstances[0]?.id}
                        onChange={setSelectedInstance}
                        options={allInstances.slice(0, 12).map((i) => ({ value: i.id, label: `#${i.id} ${i.title} [${i.status}]` }))}
                      />
                      <Button size="small" type="link" onClick={() => setActiveTab("instances")}>实例与审批历史 →</Button>
                    </Space>
                  </div>
                  {(() => {
                    const inst = currentDetail?.instance ?? allInstances.find((i) => i.id === (selectedInstance ?? allInstances[0]?.id));
                    if (!inst) return <Empty />;
                    const def = overview?.workflows.find((w) => w.code === inst.definitionCode);
                    return (
                      <>
                        <Space size={6} wrap style={{ margin: "4px 0" }}>
                          <Tag color={inst.status === "APPROVED" ? "green" : inst.status === "REJECTED" ? "red" : "cyan"}>{inst.status}</Tag>
                          <span className="rf-code">{inst.definitionCode}</span>
                          <span className="rf-dim">业务：{inst.businessType}#{inst.businessId} · 当前节点：{inst.currentNodeKey || "已结束"}</span>
                        </Space>
                        {def && <FlowChart nodes={def.nodes} tasks={currentDetail?.tasks ?? allTasks.filter((t) => t.instanceId === inst.id)} instance={inst} />}
                      </>
                    );
                  })()}
                </div>
                <div className="rf-card">
                  <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 8, flexWrap: "wrap", marginBottom: 6 }}>
                    <Text strong>业务联动样例（触发规则 → 流程 → 回调更新业务状态）</Text>
                    <Button size="small" type="link" onClick={() => setActiveTab("linkage")}>全部联动事件 →</Button>
                  </div>
                  <LinkagePanel allEvents={allEvents} allLogs={allLogs} />
                </div>
              </>
            ),
          },
          {
            key: "rules",
            label: `规则与决策表 (${rules.length})`,
            children: (
              <>
                <div className="rf-card">
                  <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: 8, marginBottom: 8 }}>
                    <Text strong>规则试运行（传入业务字段，返回命中规则 + 动作 + 逐项解释并落日志）</Text>
                    <Space size={6} wrap>
                      <Select
                        size="small"
                        style={{ minWidth: 220 }}
                        allowClear
                        placeholder="全部规则（优先级+冲突策略）"
                        value={tryCode}
                        onChange={setTryCode}
                        options={rules.map((r) => ({ value: r.code, label: `${r.code} · v${r.activeVersion}` }))}
                      />
                      <Button size="small" type="primary" icon={<PlayCircleOutlined />} loading={evaluateMutation.isPending} onClick={runEvaluate}>
                        执行
                      </Button>
                    </Space>
                  </div>
                  <Input.TextArea rows={2} value={tryFields} onChange={(e) => setTryFields(e.target.value)} className="rf-mono" />
                  {tryResult && (
                    <div style={{ marginTop: 8 }}>
                      <Space size={6} wrap>
                        <Tag color={tryResult.decision.intercepted ? "red" : "green"}>
                          {tryResult.decision.intercepted ? `INTERCEPT: ${tryResult.decision.interceptReason}` : "未拦截"}
                        </Tag>
                        <Tag color="cyan">策略 {tryResult.strategy}</Tag>
                        {tryResult.actions.map((a, i) => <Tag key={i} color="gold">{a.type}:{fmtVal(a.value)}</Tag>)}
                      </Space>
                      {tryResult.outcomes.map((o) => (
                        <div key={o.ruleCode} className="rf-card" style={{ marginTop: 6, background: "#0a192b" }}>
                          <Space size={6} wrap>
                            <Tag color={o.matched ? "green" : "default"}>{o.matched ? "命中" : "未命中"}</Tag>
                            <span className="rf-code">{o.ruleCode} v{o.versionNo}</span>
                            <span className="rf-dim">{o.reason}</span>
                          </Space>
                          <ExplainList explanations={o.explanations} />
                        </div>
                      ))}
                    </div>
                  )}
                </div>
                {isLoading ? <div className="rf-dim">加载中...</div> : <RuleCards rules={rules} onTry={(code) => { setTryCode(code); setActiveTab("rules"); }} />}
              </>
            ),
          },
          {
            key: "logs",
            label: `命中日志 (${allLogs.length})`,
            children: (
              <div className="rf-card">
                <Table rowKey="id" columns={logColumns} dataSource={allLogs} size="small" pagination={{ pageSize: 8, size: "small" }} />
              </div>
            ),
          },
          {
            key: "instances",
            label: `流程实例 (${allInstances.length})`,
            children: (
              <>
                <div className="rf-card">
                  <Space wrap style={{ marginBottom: 8 }}>
                    <Text strong>选择实例查看流转图与审批历史：</Text>
                    <Select
                      size="small"
                      style={{ minWidth: 300 }}
                      value={selectedInstance ?? allInstances[0]?.id}
                      onChange={setSelectedInstance}
                      options={allInstances.map((i) => ({ value: i.id, label: `#${i.id} ${i.title} [${i.status}]` }))}
                    />
                    <Button size="small" icon={<ClockCircleOutlined />} loading={scanMutation.isPending}
                      onClick={() => scanMutation.mutate()}>超时扫描催办</Button>
                  </Space>
                  {(() => {
                    const inst = currentDetail?.instance ?? allInstances.find((i) => i.id === (selectedInstance ?? allInstances[0]?.id));
                    if (!inst) return <Empty />;
                    const def = overview?.workflows.find((w) => w.code === inst.definitionCode);
                    return (
                      <>
                        <Space size={6} wrap style={{ marginBottom: 4 }}>
                          <Tag color={inst.status === "APPROVED" ? "green" : inst.status === "REJECTED" ? "red" : "cyan"}>{inst.status}</Tag>
                          <span className="rf-code">{inst.definitionCode}</span>
                          <span className="rf-dim">业务：{inst.businessType}#{inst.businessId} · 发起：{inst.startedBy} · v{inst.version}</span>
                        </Space>
                        {def && <FlowChart nodes={def.nodes} tasks={currentDetail?.tasks ?? allTasks.filter((t) => t.instanceId === inst.id)} instance={inst} />}
                      </>
                    );
                  })()}
                </div>
                <div className="rf-card">
                  <Text strong>审批历史（谁 / 何时 / 动作 / 意见）</Text>
                  <Table
                    rowKey="id"
                    columns={historyColumns}
                    dataSource={currentDetail?.history ?? []}
                    size="small"
                    pagination={{ pageSize: 8, size: "small" }}
                    style={{ marginTop: 8 }}
                  />
                </div>
              </>
            ),
          },
          {
            key: "tasks",
            label: `待办任务 (${pendingTasks.length})`,
            children: (
              <div className="rf-card">
                <Text className="rf-dim">真实调用 /api/ruleflow/tasks/&#123;id&#125;/approve|reject|transfer|remind，支持幂等键与乐观锁版本校验</Text>
                <div style={{ marginTop: 8 }}>
                  {pendingTasks.length === 0 && <Empty description="当前无待办" />}
                  {pendingTasks.map((t) => (
                    <div className="rf-task-row" key={t.id}>
                      <div>
                        <Text strong>#{t.id} {t.nodeName}</Text>
                        <div className="rf-dim">
                          实例 #{t.instanceId} · 处理人 {t.assignee} · {t.approveMode}
                          {t.dueAt ? ` · 截止 ${fmtTime(t.dueAt)}` : ""}
                          {t.reminderCount > 0 ? ` · 已催办 ${t.reminderCount} 次` : ""}
                        </div>
                      </div>
                      <Space size={4} wrap>
                        <Button size="small" type="primary" icon={<CheckOutlined />} onClick={() => openAction(t, "approve")}>通过</Button>
                        <Button size="small" danger icon={<CloseOutlined />} onClick={() => openAction(t, "reject")}>驳回</Button>
                        <Button size="small" icon={<SwapOutlined />} onClick={() => openAction(t, "transfer")}>转办</Button>
                        <Button size="small" icon={<ClockCircleOutlined />} onClick={() => openAction(t, "remind")}>催办</Button>
                      </Space>
                    </div>
                  ))}
                </div>
              </div>
            ),
          },
          {
            key: "linkage",
            label: `业务联动样例 (${allEvents.length})`,
            children: <LinkagePanel allEvents={allEvents} allLogs={allLogs} />,
          },
        ]}
      />

      <ActionModal
        open={Boolean(modalTask)}
        action={modalAction}
        task={modalTask}
        onClose={() => { setModalTask(null); setModalAction(""); }}
        onConfirm={(body) => {
          if (modalTask) actMutation.mutate({ id: modalTask.id, action: modalAction, body });
        }}
      />
    </div>
  );
}
