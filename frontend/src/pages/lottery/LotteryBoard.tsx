// 抽奖看板 — React + TypeScript + Ant Design / Ant Design X + Tailwind CSS
// 从移植源 client/src/App.tsx 移植到 xiaole-workbench：
// 去掉私有 SDK 依赖，改为标准 REST fetch（./api.ts），页面功能保持一致。
// 设计参考 Muse Cloud Drive：浅色底 + 白卡 + 蓝色主按钮，桌面侧栏 / 手机底部 4 Tab（全部 / 待参与 / 待开奖 / 已结束）
import { useMemo, useState, type ReactNode } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Alert,
  Avatar,
  Button,
  Card,
  Checkbox,
  DatePicker,
  Empty,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Progress,
  Result,
  Segmented,
  Select,
  Skeleton,
  Space,
  Statistic,
  Tag,
  theme,
} from "antd";
import zhCN from "antd/locale/zh_CN";
import { Bubble, XProvider } from "@ant-design/x";
import {
  CheckCircleOutlined,
  ClockCircleOutlined,
  DeleteOutlined,
  EditOutlined,
  GiftOutlined,
  HomeOutlined,
  LinkOutlined,
  PlusOutlined,
  RobotOutlined,
  SearchOutlined,
  StarFilled,
  StarOutlined,
  TrophyOutlined,
} from "@ant-design/icons";
import dayjs, { type Dayjs } from "dayjs";
import "dayjs/locale/zh-cn";
import { api, type ApiResponse, type LotteryFieldsPayload, type Platform, type Status } from "./api";
import "./lottery.css";

dayjs.locale("zh-cn");

// 与移植源 server/src/actions.ts fields 的约束一一对应（不依赖私有 SDK 宏）
const FIELDS = {
  addLottery: {
    title: { maxLength: 200 },
    prize: { maxLength: 200 },
    prizeValue: { min: 0, max: 100000000 },
    organizer: { maxLength: 120 },
    url: { maxLength: 1000 },
    resultNote: { maxLength: 500 },
    notes: { maxLength: 1000 },
  },
};

type Item = ApiResponse<"listLotteries">["items"][number];
type TabKey = "all" | "todo" | "entered" | "done";
type SortMode = "draw" | "new" | "value";

const DAILY_LIMIT = 10;

const PLATFORM_LABEL: Record<Platform, string> = { x: "X", weibo: "微博", other: "其他" };
const STATUS_LABEL: Record<Status, string> = {
  todo: "待参与",
  entered: "已参与",
  won: "已中奖",
  lost: "未中奖",
  skipped: "已跳过",
};
const REQ_OPTIONS = ["关注", "转发", "评论", "点赞", "@好友", "带话题"];

function sameDay(a: Date, b: Date) {
  return a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth() && a.getDate() === b.getDate();
}
function fmtDate(iso: string | null) {
  if (!iso) return "未定";
  const d = new Date(iso);
  return `${d.getMonth() + 1}月${d.getDate()}日 ${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}`;
}
function countdown(iso: string | null, now: Date) {
  if (!iso) return "";
  const diff = new Date(iso).getTime() - now.getTime();
  if (diff < 0) return "已过开奖时间";
  const mins = Math.floor(diff / 60000);
  if (mins < 60) return `${mins} 分钟后开奖`;
  const hours = Math.floor(mins / 60);
  if (hours < 24) return `${hours} 小时后开奖`;
  return `${Math.floor(hours / 24)} 天后开奖`;
}

interface FormValues {
  platform: Platform;
  status: Status;
  title: string;
  prize: string;
  prizeValue: number | null;
  organizer: string;
  url: string;
  requirements: string[];
  reqExtra: string;
  drawAt: Dayjs | null;
  deadlineAt: Dayjs | null;
  starred: boolean;
  resultNote: string;
  notes: string;
}

const EMPTY_VALUES: FormValues = {
  platform: "weibo",
  status: "todo",
  title: "",
  prize: "",
  prizeValue: null,
  organizer: "",
  url: "",
  requirements: ["关注", "转发"],
  reqExtra: "",
  drawAt: null,
  deadlineAt: null,
  starred: false,
  resultNote: "",
  notes: "",
};

function valuesFromItem(item: Item): FormValues {
  const reqs = item.requirements.split(/[,，、]/).map((s) => s.trim()).filter(Boolean);
  return {
    platform: item.platform,
    status: item.status,
    title: item.title,
    prize: item.prize,
    prizeValue: item.prizeValue,
    organizer: item.organizer,
    url: item.url,
    requirements: reqs.filter((r) => REQ_OPTIONS.includes(r)),
    reqExtra: reqs.filter((r) => !REQ_OPTIONS.includes(r)).join("、"),
    drawAt: item.drawAt ? dayjs(item.drawAt) : null,
    deadlineAt: item.deadlineAt ? dayjs(item.deadlineAt) : null,
    starred: item.starred,
    resultNote: item.resultNote,
    notes: item.notes,
  };
}

/** 抽奖看板页面入口（浅色主题，与移植源视觉一致）。 */
export function LotteryBoard() {
  return (
    <XProvider
      locale={zhCN}
      theme={{
        algorithm: theme.defaultAlgorithm,
        token: {
          colorPrimary: "#2f6bff",
          colorBgLayout: "#f5f7fb",
          colorBgContainer: "#ffffff",
          colorBgElevated: "#ffffff",
          colorText: "#151b28",
          colorTextSecondary: "#68738a",
          colorBorder: "#e3e8f1",
          colorBorderSecondary: "#e3e8f1",
          borderRadius: 12,
          fontFamily:
            '-apple-system, BlinkMacSystemFont, "PingFang SC", "Hiragino Sans GB", "Microsoft YaHei", "Noto Sans SC", sans-serif',
        },
        components: {
          Card: { bodyPadding: 16 },
        },
      }}
    >
      <div className="lottery-scope">
        <Board />
      </div>
    </XProvider>
  );
}

function Board() {
  const queryClient = useQueryClient();
  const query = useQuery({ queryKey: ["lotteries"], queryFn: () => api.listLotteries({}) });
  const items = useMemo(() => query.data?.items ?? [], [query.data]);
  const now = useMemo(() => new Date(), [query.data]);

  const [tab, setTab] = useState<TabKey>("all");
  const [platformFilter, setPlatformFilter] = useState<"all" | Platform>("all");
  const [search, setSearch] = useState("");
  const [sort, setSort] = useState<SortMode>("draw");
  const [starredOnly, setStarredOnly] = useState(false);
  const [dueOnly, setDueOnly] = useState(false);
  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Item | null>(null);
  const [notice, setNotice] = useState("");
  const [form] = Form.useForm<FormValues>();

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ["lotteries"] });
  const onErr = (e: unknown) => setNotice(e instanceof Error ? e.message : "操作失败，请重试");

  const save = useMutation({
    mutationFn: async (payload: { id: number | null; body: LotteryFieldsPayload }) =>
      payload.id != null
        ? await api.updateLottery({ id: payload.id, ...payload.body })
        : await api.addLottery(payload.body),
    onSuccess: (_data, payload) => {
      setFormOpen(false);
      setEditing(null);
      setNotice(payload.id != null ? "已保存修改" : "已记上看板");
      invalidate();
    },
    onError: onErr,
  });
  const setStatus = useMutation({
    mutationFn: (args: { id: number; status: Status }) => api.setStatus(args),
    onSuccess: (_d, args) => {
      setNotice(`已标记为「${STATUS_LABEL[args.status]}」`);
      invalidate();
    },
    onError: onErr,
  });
  const toggleStar = useMutation({
    mutationFn: (args: { id: number; starred: boolean }) => api.toggleStar(args),
    onSuccess: invalidate,
    onError: onErr,
  });
  const remove = useMutation({
    mutationFn: (id: number) => api.deleteLottery({ id }),
    onSuccess: () => {
      setNotice("已删除");
      invalidate();
    },
    onError: onErr,
  });

  const todayEntered = items.filter(
    (i) => i.enteredAt && sameDay(new Date(i.enteredAt), now) && i.status !== "skipped",
  ).length;
  const remaining = Math.max(0, DAILY_LIMIT - todayEntered);
  const enteredTotal = items.filter((i) => ["entered", "won", "lost"].includes(i.status)).length;
  const todo = items.filter((i) => i.status === "todo");
  const waiting = items.filter((i) => i.status === "entered");
  const dueCheck = waiting.filter((i) => i.drawAt && new Date(i.drawAt) < now);
  const won = items.filter((i) => i.status === "won");
  const lost = items.filter((i) => i.status === "lost").length;
  const done = items.filter((i) => ["won", "lost", "skipped"].includes(i.status));
  const winRate = won.length + lost > 0 ? Math.round((won.length / (won.length + lost)) * 100) : null;
  const nextDraw = waiting
    .filter((i) => i.drawAt && new Date(i.drawAt) >= now)
    .sort((a, b) => String(a.drawAt).localeCompare(String(b.drawAt)))[0];

  function visibleFor(tabKey: TabKey): Item[] {
    const q = search.trim().toLowerCase();
    const inTab = (i: Item) =>
      tabKey === "all"
        ? true
        : tabKey === "done"
          ? ["won", "lost", "skipped"].includes(i.status)
          : i.status === tabKey;
    const filtered = items.filter((i) => {
      if (!inTab(i)) return false;
      if (platformFilter !== "all" && i.platform !== platformFilter) return false;
      if (starredOnly && !i.starred) return false;
      if (dueOnly && !(i.status === "entered" && i.drawAt && new Date(i.drawAt) < now)) return false;
      if (q && !`${i.title} ${i.prize} ${i.organizer} ${i.notes}`.toLowerCase().includes(q)) return false;
      return true;
    });
    const statusRank: Record<Status, number> = { todo: 0, entered: 1, won: 2, lost: 3, skipped: 4 };
    return [...filtered].sort((a, b) => {
      if (sort === "new") return b.createdAt.localeCompare(a.createdAt);
      if (sort === "value") return (b.prizeValue ?? -1) - (a.prizeValue ?? -1);
      const rank = statusRank[a.status] - statusRank[b.status];
      if (rank !== 0) return rank;
      return (a.drawAt ?? "9999").localeCompare(b.drawAt ?? "9999");
    });
  }

  function openAdd() {
    setEditing(null);
    form.resetFields();
    form.setFieldsValue(EMPTY_VALUES);
    setFormOpen(true);
  }
  function openEdit(item: Item) {
    setEditing(item);
    form.resetFields();
    form.setFieldsValue(valuesFromItem(item));
    setFormOpen(true);
  }
  function submitForm(values: FormValues) {
    const reqs = [
      ...values.requirements,
      ...values.reqExtra.split(/[,，、]/).map((s) => s.trim()).filter(Boolean),
    ];
    save.mutate({
      id: editing?.id ?? null,
      body: {
        platform: values.platform,
        organizer: values.organizer.trim(),
        title: values.title.trim(),
        prize: values.prize.trim(),
        prizeValue: values.prizeValue,
        url: values.url.trim(),
        requirements: reqs.join("、"),
        status: values.status,
        starred: values.starred,
        drawAt: values.drawAt ? values.drawAt.toISOString() : null,
        deadlineAt: values.deadlineAt ? values.deadlineAt.toISOString() : null,
        resultNote: values.resultNote.trim(),
        notes: values.notes.trim(),
      },
    });
  }
  function markEntered(item: Item) {
    if (todayEntered >= DAILY_LIMIT) {
      setNotice(`今日已参与 ${todayEntered} 条，达到每天合计 ${DAILY_LIMIT} 条上限，先别再参与了`);
      return;
    }
    setStatus.mutate({ id: item.id, status: "entered" });
  }

  const goudanTip =
    dueCheck.length > 0
      ? `有 ${dueCheck.length} 场已过开奖日还没核对，去「待开奖」里对一下结果吧。`
      : remaining > 0
        ? `今日还可参与 ${remaining} 条（X + 微博合计 ≤ ${DAILY_LIMIT}，只做官方抽奖、按规则关注/转发/评论）。每晚约 20:27 我汇总当天官方活动，参与后记到这块板上。`
        : `今日 ${DAILY_LIMIT} 条额度已用满，明天再战。待开奖 ${waiting.length} 场，盯着开奖日就行。`;

  // 筛选 chips（同 Cloud Drive 分类 chips：白底描边，选中蓝底）
  const toolbar = (
    <div className="flex flex-wrap items-center gap-1.5" aria-label="筛选与排序">
      {(
        [
          { label: "全部平台", value: "all" },
          { label: "X", value: "x" },
          { label: "微博", value: "weibo" },
          { label: "其他", value: "other" },
        ] as const
      ).map((o) => (
        <button
          key={o.value}
          type="button"
          aria-pressed={platformFilter === o.value}
          className={`chip ${platformFilter === o.value ? "active" : ""}`}
          onClick={() => setPlatformFilter(o.value)}
        >
          {o.label}
        </button>
      ))}
      <span className="mx-1 hidden h-5 w-px bg-[var(--border)] sm:block" aria-hidden="true" />
      {(
        [
          { label: "开奖临近", value: "draw" },
          { label: "最新", value: "new" },
          { label: "价值", value: "value" },
        ] as const
      ).map((o) => (
        <button
          key={o.value}
          type="button"
          aria-label={`按${o.label}排序`}
          aria-pressed={sort === o.value}
          className={`chip ${sort === o.value ? "active" : ""}`}
          onClick={() => setSort(o.value)}
        >
          {o.label}
        </button>
      ))}
      <button
        type="button"
        aria-pressed={starredOnly}
        className={`chip ${starredOnly ? "active" : ""}`}
        onClick={() => setStarredOnly(!starredOnly)}
      >
        <StarFilled style={{ color: "var(--warn)" }} /> 重点
      </button>
      <button
        type="button"
        aria-pressed={dueOnly}
        className={`chip ${dueOnly ? "active" : ""}`}
        onClick={() => setDueOnly(!dueOnly)}
      >
        待核对{dueCheck.length > 0 ? ` ${dueCheck.length}` : ""}
      </button>
    </div>
  );

  function renderCard(item: Item) {
    const overdue = item.status === "entered" && item.drawAt && new Date(item.drawAt) < now;
    const tileClass =
      item.platform === "weibo" ? "tile-archive" : item.platform === "x" ? "tile-document" : "tile-other";
    const statusPill: Record<Status, { bg: string; fg: string }> = {
      todo: { bg: "var(--accent-soft)", fg: "var(--accent)" },
      entered: { bg: "var(--tile-folder-bg)", fg: "var(--tile-folder-fg)" },
      won: { bg: "var(--tile-image-bg)", fg: "var(--tile-image-fg)" },
      lost: { bg: "var(--surface-2)", fg: "var(--dim)" },
      skipped: { bg: "var(--surface-2)", fg: "var(--dim)" },
    };
    const pill = statusPill[item.status];
    return (
      <article key={item.id} className="card p-4">
        <div className="flex items-start gap-3">
          <span className={`tile ${tileClass} h-11 w-11 text-base font-bold`} aria-hidden="true">
            {item.platform === "weibo" ? "微" : PLATFORM_LABEL[item.platform]}
          </span>
          <div className="min-w-0 flex-1">
            <p className="text-base font-semibold leading-snug">
              {item.prize || item.title}
              {item.prizeValue != null && (
                <span className="num ml-2 align-middle text-sm font-medium text-[var(--warn)]">
                  约 ¥{item.prizeValue}
                </span>
              )}
            </p>
            {item.prize && <p className="mt-0.5 text-sm text-[var(--dim)]">{item.title}</p>}
            <p className="mt-1 text-sm text-[var(--dim)]">
              {[PLATFORM_LABEL[item.platform], item.organizer, item.requirements].filter(Boolean).join(" · ")}
            </p>
            <p className={`mt-1 text-sm ${overdue ? "font-semibold text-[var(--danger)]" : "text-[var(--dim)]"}`}>
              <ClockCircleOutlined className="mr-1" />
              开奖 {item.drawAt ? fmtDate(item.drawAt) : "未定"}
              {item.status === "entered" && item.drawAt
                ? overdue
                  ? " · 已过开奖日，待核对"
                  : ` · ${countdown(item.drawAt, now)}`
                : ""}
            </p>
            {item.deadlineAt && item.status === "todo" && (
              <p className="mt-0.5 text-sm text-[var(--warn)]">参与截止 {fmtDate(item.deadlineAt)}</p>
            )}
            {item.enteredAt && (
              <p className="mt-0.5 text-xs text-[var(--dim)]">参与于 {fmtDate(item.enteredAt)}</p>
            )}
            {item.resultNote && (
              <p className="mt-1 text-sm font-medium text-[var(--tile-image-fg)]">{item.resultNote}</p>
            )}
            {item.notes && <p className="mt-1 text-sm text-[var(--dim)]">{item.notes}</p>}
          </div>
          <span
            className="shrink-0 rounded-full px-2.5 py-1 text-xs font-semibold"
            style={{ background: pill.bg, color: pill.fg }}
          >
            {item.status === "entered" ? "待开奖" : STATUS_LABEL[item.status]}
          </span>
        </div>
        <Space wrap size={[8, 8]} className="mt-3.5">
          {item.status === "todo" && (
            <>
              <Button type="primary" shape="round" loading={setStatus.isPending} onClick={() => markEntered(item)}>
                标记已参与
              </Button>
              <Button shape="round" onClick={() => setStatus.mutate({ id: item.id, status: "skipped" })}>
                跳过
              </Button>
            </>
          )}
          {item.status === "entered" && (
            <>
              <Button
                type="primary"
                shape="round"
                icon={<TrophyOutlined />}
                onClick={() => setStatus.mutate({ id: item.id, status: "won" })}
              >
                中奖了
              </Button>
              <Button shape="round" onClick={() => setStatus.mutate({ id: item.id, status: "lost" })}>
                未中奖
              </Button>
            </>
          )}
          {(item.status === "won" || item.status === "lost" || item.status === "skipped") && (
            <Button shape="round" onClick={() => setStatus.mutate({ id: item.id, status: "todo" })}>
              改回待参与
            </Button>
          )}
          {item.url && (
            <Button shape="round" icon={<LinkOutlined />} href={item.url} target="_blank">
              官方入口
            </Button>
          )}
          <Button
            type="text"
            aria-label={item.starred ? `取消重点 ${item.title}` : `标为重点 ${item.title}`}
            aria-pressed={item.starred}
            icon={
              item.starred ? (
                <StarFilled style={{ color: "var(--warn)", fontSize: 18 }} />
              ) : (
                <StarOutlined style={{ fontSize: 18 }} />
              )
            }
            onClick={() => toggleStar.mutate({ id: item.id, starred: !item.starred })}
          />
          <Button type="text" icon={<EditOutlined />} onClick={() => openEdit(item)}>
            编辑
          </Button>
          <Popconfirm
            title="删除这条抽奖记录？"
            okText="确认删除"
            cancelText="取消"
            okButtonProps={{ danger: true, loading: remove.isPending }}
            onConfirm={() => remove.mutate(item.id)}
          >
            <Button type="text" danger icon={<DeleteOutlined />}>
              删除
            </Button>
          </Popconfirm>
        </Space>
      </article>
    );
  }

  function renderList(tabKey: TabKey) {
    if (query.isPending) return <Skeleton active paragraph={{ rows: 6 }} className="mt-4" />;
    if (query.error) {
      return (
        <Result
          status="error"
          title="看板没打开"
          subTitle={String(query.error)}
          extra={
            <Button type="primary" onClick={() => query.refetch()}>
              重试
            </Button>
          }
        />
      );
    }
    const visible = visibleFor(tabKey);
    if (visible.length === 0) {
      return (
        <div className="card mt-4 p-4">
          <Empty
            image={Empty.PRESENTED_IMAGE_SIMPLE}
            description={
              items.length === 0
                ? "票根还空着 — 还没有记过抽奖。今晚约 20:27 助手汇总 X + 微博官方活动、参与后会记到这里；你看到想参加的也可以先手动记一条。"
                : "这个 Tab / 筛选下没有记录，换个筛选或搜索词看看。"
            }
          >
            <Button type="primary" shape="round" icon={<PlusOutlined />} onClick={openAdd}>
              记一条抽奖
            </Button>
          </Empty>
        </div>
      );
    }
    return <div className="mt-4 space-y-3">{visible.map(renderCard)}</div>;
  }

  // 4 个 Tab：桌面侧栏 + 手机底部 tab（同 Cloud Drive 文件/最近/回收站/存储）
  const tabs: {
    key: TabKey;
    label: string;
    count: number;
    icon: (size: number) => ReactNode;
    badge?: number;
  }[] = [
    { key: "all", label: "全部", count: items.length, icon: (n) => <HomeOutlined style={{ fontSize: n }} /> },
    { key: "todo", label: "待参与", count: todo.length, icon: (n) => <GiftOutlined style={{ fontSize: n }} /> },
    {
      key: "entered",
      label: "待开奖",
      count: waiting.length,
      icon: (n) => <ClockCircleOutlined style={{ fontSize: n }} />,
      badge: dueCheck.length || undefined,
    },
    {
      key: "done",
      label: "已结束",
      count: done.length,
      icon: (n) => <CheckCircleOutlined style={{ fontSize: n }} />,
    },
  ];
  const activeTab = tabs.find((t) => t.key === tab) ?? { key: "all" as TabKey, label: "全部", count: items.length };

  const quotaCard = (
    <section aria-label="今日抽奖额度" className="card p-4 sm:p-5">
      <div className="flex items-start justify-between gap-4">
        <div className="min-w-0 flex-1">
          <p className="text-sm text-[var(--dim)]">
            今日已参与 · {now.getMonth() + 1}月{now.getDate()}日
          </p>
          <p className="num mt-1 text-3xl font-bold leading-none">
            {todayEntered}
            <span className="text-lg font-medium text-[var(--dim)]"> / {DAILY_LIMIT} 条</span>
          </p>
          <Progress
            className="mt-3 max-w-md"
            percent={(todayEntered / DAILY_LIMIT) * 100}
            showInfo={false}
            strokeColor="var(--accent)"
            trailColor="var(--surface-2)"
            aria-label={`今日已参与 ${todayEntered} 条，共 ${DAILY_LIMIT} 条`}
          />
          <p className="mt-2 text-sm">
            {remaining > 0 ? (
              <>
                还可参与 <b className="text-[var(--accent)]">{remaining} 条</b>
                <span className="text-[var(--dim)]">（X + 微博合计）</span>
              </>
            ) : (
              <b className="text-[var(--warn)]">今日额度已用满，明天再战</b>
            )}
          </p>
        </div>
        <div className="w-28 shrink-0 rounded-2xl bg-[var(--surface-2)] px-3 py-3 text-center sm:w-36">
          <p className="text-xs text-[var(--dim)]">最近开奖</p>
          {nextDraw ? (
            <>
              <p className="mt-1 text-base font-bold leading-snug text-[var(--accent)]">
                {countdown(nextDraw.drawAt, now).replace("开奖", "")}
              </p>
              <p className="mt-1 line-clamp-2 text-xs text-[var(--dim)]">{nextDraw.prize || nextDraw.title}</p>
              <p className="num mt-1 text-xs text-[var(--dim)]">{fmtDate(nextDraw.drawAt)}</p>
            </>
          ) : dueCheck.length > 0 ? (
            <>
              <p className="num mt-1 text-base font-bold text-[var(--warn)]">{dueCheck.length} 场</p>
              <p className="mt-1 text-xs text-[var(--dim)]">已过开奖日，待核对结果</p>
            </>
          ) : (
            <p className="mt-2 text-sm text-[var(--dim)]">暂无待开奖</p>
          )}
        </div>
      </div>
    </section>
  );

  return (
    <div className="min-h-screen bg-[var(--bg)] text-[var(--text)]">
      <div className="mx-auto flex max-w-[1200px]">
        {/* 桌面侧栏（同 Cloud Drive） */}
        <aside className="sticky top-11 hidden h-[calc(100vh-44px)] w-64 shrink-0 flex-col border-r border-[var(--border)] bg-[var(--surface)] px-4 py-6 md:flex">
          <div className="mb-6 flex items-center gap-3 px-2">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-[var(--accent)] text-[var(--on-accent)]">
              <GiftOutlined style={{ fontSize: 20 }} />
            </span>
            <div className="min-w-0">
              <p className="truncate text-[15px] font-semibold leading-tight">抽奖</p>
              <p className="text-xs text-[var(--dim)]">X + 微博官方活动</p>
            </div>
          </div>
          <nav aria-label="抽奖导航" className="flex flex-col gap-0.5">
            {tabs.map((t) => (
              <button
                key={t.key}
                type="button"
                onClick={() => setTab(t.key)}
                aria-current={tab === t.key ? "page" : undefined}
                className={`flex w-full items-center gap-3 rounded-xl px-3 py-2.5 text-left text-sm transition-colors ${
                  tab === t.key
                    ? "bg-[var(--accent-soft)] font-semibold text-[var(--accent)]"
                    : "text-[var(--dim)] hover:bg-[var(--surface-2)] hover:text-[var(--text)]"
                }`}
              >
                {t.icon(18)}
                <span className="flex-1">{t.label}</span>
                {t.badge != null && (
                  <span className="num rounded-full bg-[var(--warn)] px-1.5 py-0.5 text-[11px] font-semibold leading-none text-white">
                    {t.badge}
                  </span>
                )}
                <span className="num text-xs text-[var(--dim)]">{t.count}</span>
              </button>
            ))}
          </nav>
          <div className="mt-auto pt-6">
            <div className="rounded-2xl bg-[var(--surface-2)] p-3.5" aria-label="今日额度">
              <span className="mb-2 flex items-center justify-between text-xs">
                <span className="font-semibold">今日额度</span>
                <span className="num text-[var(--dim)]">
                  {todayEntered} / {DAILY_LIMIT}
                </span>
              </span>
              <span
                className="block h-1.5 overflow-hidden rounded-full bg-[var(--border)]"
                role="progressbar"
                aria-valuenow={todayEntered}
                aria-valuemin={0}
                aria-valuemax={DAILY_LIMIT}
                aria-label="今日已参与条数"
              >
                <span
                  className="block h-full rounded-full bg-[var(--accent)]"
                  style={{ width: `${Math.max((todayEntered / DAILY_LIMIT) * 100, todayEntered ? 4 : 0)}%` }}
                />
              </span>
              <span className="mt-2 block text-xs text-[var(--dim)]">
                {remaining > 0 ? `还可参与 ${remaining} 条` : "今日额度已用满"}
              </span>
            </div>
          </div>
        </aside>

        {/* 主列 */}
        <main className="min-w-0 flex-1 px-4 pb-32 pt-4 md:px-8 md:pb-12 md:pt-6">
          <div className="mx-auto w-full max-w-3xl">
            {/* 顶部：搜索 + 记一条（同 Cloud Drive 搜索 + 上传） */}
            <div className="flex items-center gap-2.5">
              <label className="relative min-w-0 flex-1 md:max-w-xl">
                <SearchOutlined className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--dim)]" />
                <input
                  aria-label="搜索抽奖"
                  value={search}
                  placeholder="搜奖品 / 主办方"
                  onChange={(e) => setSearch(e.target.value)}
                  className="h-11 w-full rounded-xl border border-[var(--border)] bg-[var(--surface)] pl-10 pr-3 text-[15px] shadow-[var(--shadow)] outline-none transition-colors placeholder:text-[var(--dim)] focus:border-[var(--accent)]"
                />
              </label>
              <button type="button" className="primary-btn h-11 shrink-0 !px-3.5 sm:!px-4" onClick={openAdd}>
                <PlusOutlined /> 记一条抽奖
              </button>
            </div>

            <div className="mt-3">{toolbar}</div>

            <div className="mt-5 flex items-baseline gap-2">
              <h1 className="text-xl font-bold leading-tight sm:text-[22px]">{activeTab.label}</h1>
              <span className="num text-sm text-[var(--dim)]">{activeTab.count} 条</span>
            </div>

            <div className="mt-3">{quotaCard}</div>

            {/* 战绩 */}
            <section aria-label="抽奖战绩" className="mt-3 grid grid-cols-4 gap-2 sm:gap-3">
              <Card size="small" className="text-center shadow-[var(--shadow)]">
                <Statistic title="累计参与" value={enteredTotal} />
              </Card>
              <Card size="small" className="text-center shadow-[var(--shadow)]">
                <Statistic title="待开奖" value={waiting.length} />
              </Card>
              <Card size="small" className="text-center shadow-[var(--shadow)]">
                <Statistic title="已中奖" value={won.length} prefix={<TrophyOutlined />} />
              </Card>
              <Card size="small" className="text-center shadow-[var(--shadow)]">
                <Statistic title="中奖率" value={winRate ?? "—"} suffix={winRate == null ? "" : "%"} />
              </Card>
            </section>

            {/* 助手提示（Ant Design X Bubble） */}
            <div className="mt-4">
              <Bubble
                header="助手"
                avatar={<Avatar icon={<RobotOutlined />} style={{ background: "var(--accent)" }} />}
                content={goudanTip}
                variant="filled"
                shape="round"
              />
            </div>

            {notice && (
              <Alert
                className="mt-4"
                type="success"
                showIcon
                icon={<CheckCircleOutlined />}
                message={notice}
                closable
                onClose={() => setNotice("")}
                role="status"
              />
            )}

            {tab === "entered" && dueCheck.length > 0 && (
              <Alert
                className="mt-4"
                type="warning"
                showIcon
                message={`${dueCheck.length} 场已过开奖日，核对后点「中奖了 / 未中奖」`}
              />
            )}
            {tab === "done" && (
              <Space wrap className="mt-4">
                <Tag color="success">已中奖 {won.length}</Tag>
                <Tag>未中奖 {lost}</Tag>
                <Tag>已跳过 {items.filter((i) => i.status === "skipped").length}</Tag>
                {winRate != null && <Tag color="blue">中奖率 {winRate}%</Tag>}
              </Space>
            )}

            {renderList(tab)}
          </div>
        </main>
      </div>

      {/* 手机底部 tab（同 Cloud Drive 文件/最近/回收站/存储） */}
      <nav
        aria-label="抽奖主导航"
        className="fixed inset-x-0 bottom-0 z-40 border-t border-[var(--border)] bg-[var(--surface)] pb-safe md:hidden"
      >
        <div className="mx-auto grid max-w-lg grid-cols-4">
          {tabs.map((t) => (
            <button
              key={t.key}
              type="button"
              onClick={() => setTab(t.key)}
              aria-current={tab === t.key ? "page" : undefined}
              className={`relative flex flex-col items-center gap-0.5 pb-1.5 pt-2 text-[11px] leading-tight ${
                tab === t.key ? "font-semibold text-[var(--accent)]" : "text-[var(--dim)]"
              }`}
            >
              <span className="relative">
                {t.icon(22)}
                {t.badge != null && (
                  <span className="num absolute -right-3 -top-1.5 rounded-full bg-[var(--warn)] px-1 py-px text-[10px] font-semibold leading-none text-white">
                    {t.badge}
                  </span>
                )}
              </span>
              {t.label}
            </button>
          ))}
        </div>
      </nav>

      {/* 新增 / 编辑（antd Modal + Form） */}
      <Modal
        title={editing ? "编辑抽奖" : "记一条抽奖"}
        open={formOpen}
        onCancel={() => setFormOpen(false)}
        footer={null}
        destroyOnHidden
        width={560}
      >
        <Form<FormValues>
          form={form}
          layout="vertical"
          initialValues={EMPTY_VALUES}
          onFinish={submitForm}
          requiredMark={false}
        >
          <div className="grid grid-cols-2 gap-3">
            <Form.Item name="platform" label="平台">
              <Segmented
                block
                aria-label="平台"
                options={[
                  { label: "微博", value: "weibo" },
                  { label: "X", value: "x" },
                  { label: "其他", value: "other" },
                ]}
              />
            </Form.Item>
            <Form.Item name="status" label="状态">
              <Select
                aria-label="状态"
                options={[
                  { label: "待参与", value: "todo" },
                  { label: "已参与（待开奖）", value: "entered" },
                  { label: "已中奖", value: "won" },
                  { label: "未中奖", value: "lost" },
                  { label: "已跳过", value: "skipped" },
                ]}
              />
            </Form.Item>
          </div>
          <Form.Item
            name="title"
            label="活动标题 *"
            rules={[{ required: true, whitespace: true, message: "请填写活动标题" }]}
          >
            <Input {...FIELDS.addLottery.title} aria-label="活动标题" placeholder="如：官方转发抽奖活动" />
          </Form.Item>
          <div className="grid grid-cols-[1fr_8rem] gap-3">
            <Form.Item name="prize" label="奖品">
              <Input {...FIELDS.addLottery.prize} aria-label="奖品" placeholder="如：iPhone 17 一台" />
            </Form.Item>
            <Form.Item name="prizeValue" label="估值 ¥">
              <InputNumber
                aria-label="奖品估值"
                placeholder="选填"
                min={FIELDS.addLottery.prizeValue.min}
                max={FIELDS.addLottery.prizeValue.max}
                className="w-full"
              />
            </Form.Item>
          </div>
          <Form.Item name="organizer" label="主办方">
            <Input {...FIELDS.addLottery.organizer} aria-label="主办方" placeholder="官方账号名" />
          </Form.Item>
          <Form.Item
            name="url"
            label="官方入口链接"
            rules={[
              {
                pattern: /^https?:\/\/\S*$/i,
                message: "官方入口链接要以 http:// 或 https:// 开头",
              },
            ]}
          >
            <Input {...FIELDS.addLottery.url} aria-label="官方入口链接" placeholder="https://…" />
          </Form.Item>
          <Form.Item name="requirements" label="参与条件">
            <Checkbox.Group options={REQ_OPTIONS} aria-label="参与条件" />
          </Form.Item>
          <Form.Item name="reqExtra">
            <Input aria-label="其他参与条件" placeholder="其他条件（选填）" />
          </Form.Item>
          <div className="grid grid-cols-2 gap-3">
            <Form.Item name="drawAt" label="开奖时间">
              <DatePicker showTime format="YYYY-MM-DD HH:mm" aria-label="开奖时间" className="w-full" />
            </Form.Item>
            <Form.Item name="deadlineAt" label="参与截止">
              <DatePicker showTime format="YYYY-MM-DD HH:mm" aria-label="参与截止时间" className="w-full" />
            </Form.Item>
          </div>
          <Form.Item name="starred" valuePropName="checked">
            <Checkbox>★ 重点盯这场</Checkbox>
          </Form.Item>
          <Form.Item name="resultNote" label="结果备注">
            <Input
              {...FIELDS.addLottery.resultNote}
              aria-label="结果备注"
              placeholder="中奖后填领奖方式 / 快递单号等"
            />
          </Form.Item>
          <Form.Item name="notes" label="备注">
            <Input.TextArea {...FIELDS.addLottery.notes} aria-label="备注" rows={2} />
          </Form.Item>
          <Space className="w-full" direction="vertical">
            <Button type="primary" htmlType="submit" block size="large" shape="round" loading={save.isPending}>
              {editing ? "保存修改" : "记上看板"}
            </Button>
            <Button block shape="round" onClick={() => setFormOpen(false)}>
              取消
            </Button>
          </Space>
        </Form>
      </Modal>
    </div>
  );
}
