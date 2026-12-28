import { useEffect, useMemo, useRef, useState, type PointerEvent as ReactPointerEvent, type ReactNode } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Building2,
  Check,
  ChevronRight,
  Play,
  Plus,
  RotateCcw,
  Square,
  Trash2,
  TriangleAlert,
  Users,
  X,
  ZoomIn,
  ZoomOut,
} from "lucide-react";
import { Badge, Button, Segmented, theme } from "antd";
import { XProvider } from "@ant-design/x";
import { api, type Employee, type Status } from "./api";

const STATUS_META: Record<Status, { label: string; color: string }> = {
  working: { label: "正在工作", color: "#34d399" },
  pending: { label: "待拍板", color: "#fbbf24" },
  blocked: { label: "卡住", color: "#f87171" },
  done: { label: "已完成", color: "#60a5fa" },
};
const STATUS_ORDER: Status[] = ["working", "pending", "blocked", "done"];

const FLOOR_META: Record<number, { label: string; short: string }> = {
  1: { label: "1楼求职", short: "求职" },
  2: { label: "2楼运营", short: "运营" },
  3: { label: "3楼董事长", short: "董事长" },
};

function StatusDot({ status, live = false }: { status: Status; live?: boolean }) {
  const color = STATUS_META[status].color;
  return (
    <span
      aria-hidden
      className={`inline-block h-2 w-2 shrink-0 rounded-full ${live && status === "working" ? "status-dot-live" : ""}`}
      style={{ backgroundColor: color, color }}
    />
  );
}

function Robot({ status, chairman, seed }: { status: Status; chairman: boolean; seed: number }) {
  const color = STATUS_META[status].color;
  const delay = `${(seed % 5) * 0.35}s`;
  return (
    <svg
      viewBox="0 0 48 58"
      className="robot-bob h-12 w-10 drop-shadow-[0_4px_10px_rgba(0,0,0,0.55)]"
      style={{ animationDelay: delay }}
      aria-hidden
    >
      {/* 天线 */}
      <line x1="24" y1="10" x2="24" y2="4" stroke="#94a3b8" strokeWidth="2" strokeLinecap="round" />
      <circle cx="24" cy="3.5" r="2.6" fill={chairman ? "#fbbf24" : color} />
      {/* 耳朵 */}
      <rect x="4" y="18" width="4" height="9" rx="2" fill="#64748b" />
      <rect x="40" y="18" width="4" height="9" rx="2" fill="#64748b" />
      {/* 头 */}
      <rect x="8" y="10" width="32" height="24" rx="9" fill="#e2e8f0" />
      <rect x="12" y="14" width="24" height="16" rx="7" fill="#0b1b2e" />
      <circle cx="19" cy="21" r="2.6" fill={color} />
      <circle cx="29" cy="21" r="2.6" fill={color} />
      <path d="M20 26.5 Q24 28.5 28 26.5" stroke={color} strokeWidth="1.6" fill="none" strokeLinecap="round" />
      {/* 身体 */}
      <path d="M15 36 h18 l3 14 a3 3 0 0 1 -3 3.6 H15 a3 3 0 0 1 -3 -3.6 Z" fill="#cbd5e1" />
      <circle cx="24" cy="44" r="3" fill={color} opacity="0.9" />
      {/* 手臂 */}
      <path d="M13 39 q-5 4 -4 9" stroke="#94a3b8" strokeWidth="3" fill="none" strokeLinecap="round" />
      <path d="M35 39 q5 4 4 9" stroke="#94a3b8" strokeWidth="3" fill="none" strokeLinecap="round" />
    </svg>
  );
}

function Sheet({
  title,
  onClose,
  children,
}: {
  title: string;
  onClose: () => void;
  children: ReactNode;
}) {
  return (
    <div className="fixed inset-0 z-50" role="dialog" aria-modal="true" aria-label={title}>
      <button
        type="button"
        aria-label="关闭面板"
        className="absolute inset-0 h-full w-full bg-black/60 backdrop-blur-[2px]"
        onClick={onClose}
      />
      <div className="absolute inset-x-0 bottom-0 mx-auto max-h-[88dvh] w-full max-w-lg overflow-y-auto rounded-t-3xl border border-[var(--border)] bg-[#0a1729] px-4 pt-3 pb-safe shadow-2xl sm:top-1/2 sm:bottom-auto sm:-translate-y-1/2 sm:rounded-3xl sm:pb-5">
        <div className="mb-3 flex items-center justify-between">
          <h2 className="text-base font-semibold">{title}</h2>
          <button
            type="button"
            aria-label="关闭"
            onClick={onClose}
            className="flex h-9 w-9 items-center justify-center rounded-full border border-[var(--border)] text-[var(--dim)]"
          >
            <X size={17} />
          </button>
        </div>
        {children}
      </div>
    </div>
  );
}

export function ExecutiveBoard() {
  const queryClient = useQueryClient();
  const employeesQuery = useQuery({
    queryKey: ["employees"],
    queryFn: () => api.listEmployees({}),
  });
  const employees = useMemo(() => employeesQuery.data?.employees ?? [], [employeesQuery.data]);

  const [floorTab, setFloorTab] = useState(0); // 0=全景
  const [sheet, setSheet] = useState<null | "roster" | "blockers">(null);
  const [selectedName, setSelectedName] = useState<string | null>(null);
  const [tourIndex, setTourIndex] = useState<number | null>(null);
  const [notice, setNotice] = useState("");
  const [view, setView] = useState({ rx: 3, ry: -4, scale: 1 });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ["employees"] });

  useEffect(() => {
    if (!notice) return;
    const t = setTimeout(() => setNotice(""), 2600);
    return () => clearTimeout(t);
  }, [notice]);

  const counts = useMemo(() => {
    const c: Record<Status, number> = { working: 0, pending: 0, blocked: 0, done: 0 };
    for (const e of employees) c[e.status] += 1;
    return c;
  }, [employees]);
  const blockerCount = counts.pending + counts.blocked;

  // 场景顺序：3楼在上、1楼在下
  const sceneEmployees = useMemo(
    () => [...employees].sort((a, b) => b.floor - a.floor || a.sortOrder - b.sortOrder || a.id - b.id),
    [employees],
  );
  const visibleFloors = floorTab === 0 ? [3, 2, 1] : [floorTab];

  const selected = selectedName ? (employees.find((e) => e.name === selectedName) ?? null) : null;
  const tourEmployee = tourIndex !== null ? (sceneEmployees[tourIndex] ?? null) : null;

  // 巡视轮播
  useEffect(() => {
    if (tourIndex === null) return;
    const emp = sceneEmployees[tourIndex];
    if (emp) {
      document
        .getElementById(`emp-card-${emp.id}`)
        ?.scrollIntoView({ behavior: "smooth", block: "center" });
    }
    const t = setTimeout(() => {
      setTourIndex((cur) => {
        if (cur === null) return null;
        return cur + 1 >= sceneEmployees.length ? null : cur + 1;
      });
    }, 1900);
    return () => clearTimeout(t);
  }, [tourIndex, sceneEmployees]);

  const startTour = () => {
    if (sceneEmployees.length === 0) return;
    setFloorTab(0);
    setTourIndex(0);
  };

  const openDetail = (name: string) => {
    setTourIndex(null);
    setSheet(null);
    setSelectedName(name);
  };

  // ---- 拖动旋转 / 双指缩放 ----
  const pointers = useRef(new Map<number, { x: number; y: number }>());
  const pinchDist = useRef<number | null>(null);

  const onScenePointerDown = (e: ReactPointerEvent<HTMLDivElement>) => {
    if ((e.target as HTMLElement).closest("button") && pointers.current.size === 0) return;
    pointers.current.set(e.pointerId, { x: e.clientX, y: e.clientY });
    e.currentTarget.setPointerCapture(e.pointerId);
    if (pointers.current.size === 2) {
      const [a, b] = [...pointers.current.values()];
      if (a && b) pinchDist.current = Math.hypot(a.x - b.x, a.y - b.y);
    }
  };
  const onScenePointerMove = (e: ReactPointerEvent<HTMLDivElement>) => {
    const prev = pointers.current.get(e.pointerId);
    if (!prev) return;
    const dx = e.clientX - prev.x;
    const dy = e.clientY - prev.y;
    pointers.current.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (pointers.current.size === 2) {
      const [a, b] = [...pointers.current.values()];
      if (a && b) {
        const dist = Math.hypot(a.x - b.x, a.y - b.y);
        if (pinchDist.current && pinchDist.current > 0) {
          const ratio = dist / pinchDist.current;
          setView((v) => ({ ...v, scale: Math.min(1.7, Math.max(0.75, v.scale * ratio)) }));
        }
        pinchDist.current = dist;
      }
      return;
    }
    if (pointers.current.size === 1) {
      setView((v) => ({
        ...v,
        ry: Math.min(16, Math.max(-16, v.ry + dx * 0.09)),
        rx: Math.min(10, Math.max(-4, v.rx - dy * 0.04)),
      }));
    }
  };
  const endPointer = (e: ReactPointerEvent<HTMLDivElement>) => {
    pointers.current.delete(e.pointerId);
    if (pointers.current.size < 2) pinchDist.current = null;
  };

  const seedMutation = useMutation({
    mutationFn: () => api.seedInitialEmployees({}),
    onSuccess: (r) => {
      setNotice(r.seeded > 0 ? `已写入初始团队 ${r.seeded} 人` : "名单已有数据，未覆盖");
      invalidate();
    },
    onError: () => setNotice("初始化失败，请稍后再试"),
  });

  const lastUpdated = useMemo(() => {
    if (employees.length === 0) return null;
    const max = Math.max(...employees.map((e) => new Date(e.updatedAt).getTime()));
    return new Date(max);
  }, [employees]);

  return (
    <XProvider
      theme={{
        algorithm: theme.darkAlgorithm,
        token: {
          colorPrimary: "#22d3ee",
          colorTextLightSolid: "#04222e",
          colorBgContainer: "#0a1729",
          colorBorder: "#1e3a55",
          borderRadius: 14,
        },
        components: {
          Segmented: {
            trackBg: "#0a1729",
            itemSelectedBg: "#22d3ee",
            itemSelectedColor: "#04222e",
            itemColor: "#cbd5e1",
          },
        },
      }}
    >
    <div className="min-h-screen text-[var(--text)]">
      <main className="mx-auto w-full max-w-5xl px-3 pt-3 pb-safe sm:px-5">
        {/* 标题与更新时间同行 */}
        <header className="mb-2 flex items-baseline justify-between gap-3">
          <h1 className="text-lg font-bold tracking-wide whitespace-nowrap sm:text-xl">
            3D AI 总裁办公室
          </h1>
          <p className="shrink-0 text-[11px] text-[var(--dim)]">
            {lastUpdated
              ? `更新于 ${lastUpdated.toLocaleString("zh-CN", { month: "numeric", day: "numeric", hour: "2-digit", minute: "2-digit" })}`
              : "数字员工状态看板"}
          </p>
        </header>

        {/* 状态汇总：五等分小格，数字大、标签小 */}
        <div className="mb-2 grid grid-cols-5 divide-x divide-[var(--border)]/60 rounded-2xl border border-[var(--border)] bg-[#0a1729]/85 shadow-[0_0_24px_rgba(34,211,238,0.08)]">
          <div className="flex flex-col items-center gap-1 py-2">
            <span className="font-mono text-lg leading-none font-bold">{employees.length}</span>
            <span className="flex items-center gap-1 text-[11px] whitespace-nowrap text-[var(--dim)]">
              <Users size={11} className="text-[var(--accent)]" />
              在岗
            </span>
          </div>
          {STATUS_ORDER.map((s) => (
            <div key={s} className="flex flex-col items-center gap-1 py-2">
              <span
                className="font-mono text-lg leading-none font-bold"
                style={{ color: STATUS_META[s].color }}
              >
                {counts[s]}
              </span>
              <span className="flex items-center gap-1 text-[11px] whitespace-nowrap text-[var(--dim)]">
                <StatusDot status={s} live />
                {STATUS_META[s].label}
              </span>
            </div>
          ))}
        </div>

        {/* 三个主按钮：Ant Design Button 等宽 */}
        <div className="mb-2 grid grid-cols-3 gap-2">
          <Button
            size="large"
            block
            icon={<Building2 size={17} className="text-[var(--accent)]" />}
            onClick={() => setSheet("roster")}
            style={{ height: 44, fontWeight: 500 }}
          >
            数字员工
          </Button>
          <Button
            size="large"
            block
            icon={<TriangleAlert size={17} className="text-amber-400" />}
            onClick={() => setSheet("blockers")}
            style={{ height: 44, fontWeight: 500, borderColor: "rgba(251,191,36,0.5)" }}
          >
            卡点清单
            <Badge
              count={blockerCount}
              color="#fbbf24"
              style={{ color: "#451a03", fontWeight: 700, boxShadow: "none" }}
            />
          </Button>
          {tourIndex === null ? (
            <Button
              type="primary"
              size="large"
              block
              icon={<Play size={17} />}
              onClick={startTour}
              disabled={employees.length === 0}
              style={{ height: 44, fontWeight: 700 }}
            >
              开始巡视
            </Button>
          ) : (
            <Button
              type="primary"
              size="large"
              block
              icon={<Square size={16} />}
              onClick={() => setTourIndex(null)}
              style={{ height: 44, fontWeight: 700, background: "#fbbf24", color: "#451a03" }}
            >
              停止巡视
            </Button>
          )}
        </div>

        {/* 楼层 tab：Ant Design Segmented 四等宽 */}
        <Segmented
          block
          size="large"
          aria-label="楼层"
          className="mb-2 [&_.ant-segmented-item-label]:px-0.5! [&_.ant-segmented-item-label]:text-[13px]!"
          value={floorTab}
          options={[
            { value: 0, label: "全景" },
            { value: 1, label: "1楼求职" },
            { value: 2, label: "2楼运营" },
            { value: 3, label: "3楼董事长" },
          ]}
          onChange={(value) => {
            setFloorTab(Number(value));
            setTourIndex(null);
          }}
        />

        {/* 办公室场景 */}
        {employeesQuery.isPending ? (
          <div className="flex h-64 items-center justify-center rounded-3xl border border-[var(--border)] bg-[#081426] text-sm text-[var(--dim)]">
            正在打开办公室…
          </div>
        ) : employeesQuery.isError ? (
          <div className="flex h-64 flex-col items-center justify-center gap-3 rounded-3xl border border-[var(--border)] bg-[#081426] px-6 text-center">
            <p className="text-sm text-[var(--dim)]">名单加载失败，检查一下网络再试。</p>
            <button
              type="button"
              onClick={() => employeesQuery.refetch()}
              className="rounded-xl bg-cyan-400 px-4 py-2 text-sm font-bold text-cyan-950"
            >
              重新加载
            </button>
          </div>
        ) : employees.length === 0 ? (
          <div className="flex h-64 flex-col items-center justify-center gap-3 rounded-3xl border border-[var(--border)] bg-[#081426] px-6 text-center">
            <p className="text-sm text-[var(--dim)]">办公室还空着，点下面把数字团队请进来。</p>
            <button
              type="button"
              onClick={() => seedMutation.mutate()}
              disabled={seedMutation.isPending}
              className="rounded-xl bg-cyan-400 px-4 py-2.5 text-sm font-bold text-cyan-950 disabled:opacity-50"
            >
              {seedMutation.isPending ? "正在入职…" : "写入初始团队名单"}
            </button>
          </div>
        ) : (
          <section
            aria-label="办公室场景"
            className="relative overflow-hidden rounded-3xl border border-cyan-300/20 shadow-[0_18px_50px_rgba(0,0,0,0.55),inset_0_0_60px_rgba(14,60,110,0.35)]"
            style={{
              background:
                "linear-gradient(180deg,#0a1f3d 0%,#081831 34%,#071426 68%,#050e1e 100%)",
              touchAction: "pan-y",
            }}
            onPointerDown={onScenePointerDown}
            onPointerMove={onScenePointerMove}
            onPointerUp={endPointer}
            onPointerCancel={endPointer}
          >
            {/* 星空 */}
            <div aria-hidden className="pointer-events-none absolute inset-0">
              {[
                [6, 4], [16, 9], [28, 3], [42, 7], [57, 4], [71, 8], [84, 3], [93, 10],
                [11, 22], [90, 26], [48, 14], [66, 18],
              ].map(([x, y], i) => (
                <span
                  key={i}
                  className="star-twinkle absolute h-1 w-1 rounded-full bg-cyan-100"
                  style={{ left: `${x}%`, top: `${y}%`, animationDelay: `${i * 0.4}s` }}
                />
              ))}
              <span className="absolute top-2 left-[46%] h-6 w-6 rounded-full bg-amber-100/90 shadow-[0_0_24px_rgba(254,243,199,0.7)]" />
            </div>

            {/* 视角控制 */}
            <div className="absolute top-2.5 right-2.5 z-30 flex gap-1.5">
              <button
                type="button"
                aria-label="缩小场景"
                onClick={() => setView((v) => ({ ...v, scale: Math.max(0.75, v.scale - 0.12) }))}
                className="flex h-9 w-9 items-center justify-center rounded-full border border-cyan-300/30 bg-[#081426]/80 text-cyan-200"
              >
                <ZoomOut size={16} />
              </button>
              <button
                type="button"
                aria-label="复位视角"
                onClick={() => setView({ rx: 3, ry: -4, scale: 1 })}
                className="flex h-9 w-9 items-center justify-center rounded-full border border-cyan-300/30 bg-[#081426]/80 text-cyan-200"
              >
                <RotateCcw size={16} />
              </button>
              <button
                type="button"
                aria-label="放大场景"
                onClick={() => setView((v) => ({ ...v, scale: Math.min(1.7, v.scale + 0.12) }))}
                className="flex h-9 w-9 items-center justify-center rounded-full border border-cyan-300/30 bg-[#081426]/80 text-cyan-200"
              >
                <ZoomIn size={16} />
              </button>
            </div>

            <div
              className="relative transition-transform duration-150 ease-out will-change-transform"
              style={{
                transform: `perspective(1300px) rotateX(${view.rx}deg) rotateY(${view.ry}deg) scale(${view.scale})`,
                transformOrigin: "50% 42%",
              }}
            >
              {visibleFloors.map((floor) => {
                const floorEmployees = sceneEmployees.filter((e) => e.floor === floor);
                const meta = FLOOR_META[floor];
                return (
                  <div key={floor} className="relative">
                    {/* 落地窗夜景 */}
                    <div
                      aria-hidden
                      className="pointer-events-none absolute inset-0 opacity-70"
                      style={{
                        backgroundImage:
                          "repeating-linear-gradient(90deg, rgba(103,232,249,0.13) 0 1px, transparent 1px 64px), repeating-linear-gradient(0deg, rgba(103,232,249,0.07) 0 1px, transparent 1px 44px), radial-gradient(30% 55% at 18% 30%, rgba(56,130,246,0.20), transparent 70%), radial-gradient(26% 50% at 82% 24%, rgba(251,191,36,0.10), transparent 70%)",
                      }}
                    />
                    {/* 远处楼群剪影 */}
                    <svg
                      aria-hidden
                      className="pointer-events-none absolute right-0 bottom-2 left-0 h-16 w-full opacity-35"
                      viewBox="0 0 400 64"
                      preserveAspectRatio="none"
                    >
                      <path
                        d="M0 64 V34 h26 V20 h18 v18 h22 V12 h20 v30 h24 V26 h16 v14 h26 V16 h18 v24 h22 V30 h20 v-12 h18 v26 h24 V22 h16 v18 h26 V14 h20 v28 h22 V28 h18 v36 Z"
                        fill="#0d2b4d"
                      />
                      {Array.from({ length: 42 }).map((_, i) => (
                        <rect
                          key={i}
                          x={(i * 37) % 392 + 3}
                          y={18 + ((i * 23) % 38)}
                          width="2.4"
                          height="3.2"
                          fill={i % 3 === 0 ? "#fcd34d" : "#7dd3fc"}
                          opacity="0.85"
                        />
                      ))}
                    </svg>
                    {/* 楼梯 */}
                    <svg
                      aria-hidden
                      className="pointer-events-none absolute right-1 bottom-2 z-0 h-24 w-12 opacity-40"
                      viewBox="0 0 48 96"
                    >
                      <path
                        d="M4 92 h10 v-12 h10 v-12 h10 v-12 h10"
                        fill="none"
                        stroke="#67e8f9"
                        strokeWidth="2"
                      />
                      <path d="M2 84 L46 36" stroke="#67e8f9" strokeWidth="1.4" opacity="0.7" />
                    </svg>

                    <div className="relative z-10 flex items-center gap-2 px-3 pt-2.5">
                      <span className="rounded-md border border-amber-300/40 bg-[#1a1405]/70 px-2 py-0.5 text-xs font-semibold text-amber-200">
                        {meta?.label}
                      </span>
                      <span className="text-[11px] text-[var(--dim)]">在岗 {floorEmployees.length} 人</span>
                    </div>

                    <div
                      className={`relative z-10 grid gap-x-2 gap-y-3 px-2.5 pt-2 pb-4 ${
                        floorTab === 0
                          ? "grid-cols-3 lg:grid-cols-6"
                          : "grid-cols-2 sm:grid-cols-3 lg:grid-cols-4"
                      }`}
                    >
                      {floorEmployees.map((emp, idx) => {
                        const color = STATUS_META[emp.status].color;
                        const touring = tourEmployee?.id === emp.id;
                        return (
                          <div key={emp.id} className="flex min-w-0 flex-col items-center">
                            <button
                              type="button"
                              id={`emp-card-${emp.id}`}
                              aria-label={`${emp.name}，${STATUS_META[emp.status].label}，${emp.task}，点开改任务`}
                              onClick={() => openDetail(emp.name)}
                              className={`card-float w-full rounded-xl border px-2 py-1.5 text-left backdrop-blur-sm transition-transform ${
                                touring ? "tour-highlight z-20 scale-[1.06]" : ""
                              }`}
                              style={{
                                borderColor: `${color}b3`,
                                backgroundColor: "rgba(7,19,36,0.88)",
                                boxShadow: `0 6px 18px rgba(0,0,0,0.45), inset 0 0 14px ${color}14`,
                                animationDelay: `${(idx % 4) * 0.5}s`,
                              }}
                            >
                              <span className="flex items-center gap-1.5">
                                <StatusDot status={emp.status} live />
                                <span className="min-w-0 flex-1 text-[13px] leading-tight font-semibold break-all">
                                  {emp.name}
                                </span>
                                <span
                                  className="hidden shrink-0 text-[11px] font-medium lg:inline"
                                  style={{ color }}
                                >
                                  {STATUS_META[emp.status].label}
                                </span>
                              </span>
                              <span className="mt-0.5 line-clamp-3 block text-[11px] leading-snug text-slate-300 lg:line-clamp-2">
                                <span className="font-medium lg:hidden" style={{ color }}>
                                  {STATUS_META[emp.status].label} ·{" "}
                                </span>
                                {emp.duty} · “{emp.task}”
                              </span>
                            </button>
                            <span
                              aria-hidden
                              className="h-3 w-px"
                              style={{ backgroundColor: `${color}99` }}
                            />
                            <button
                              type="button"
                              aria-label={`点${emp.name}的机器人改任务`}
                              onClick={() => openDetail(emp.name)}
                              className={`flex flex-col items-center ${touring ? "scale-110" : ""} transition-transform`}
                            >
                              <Robot status={emp.status} chairman={floor === 3} seed={emp.id} />
                              {/* 工位桌 */}
                              <span
                                aria-hidden
                                className="mt-0.5 block h-1.5 w-14 rounded-full bg-gradient-to-r from-cyan-900 via-cyan-300/50 to-cyan-900 shadow-[0_3px_8px_rgba(0,0,0,0.6)]"
                              />
                            </button>
                          </div>
                        );
                      })}
                      {floorEmployees.length === 0 && (
                        <p className="col-span-full py-6 text-center text-sm text-[var(--dim)]">
                          这一层暂时没人
                        </p>
                      )}
                    </div>

                    {/* 楼板 */}
                    <div
                      aria-hidden
                      className="relative z-10 h-2 bg-gradient-to-r from-transparent via-cyan-300/45 to-transparent shadow-[0_2px_14px_rgba(103,232,249,0.35)]"
                    />
                  </div>
                );
              })}
            </div>

            {/* 巡视横幅 */}
            {tourEmployee && tourIndex !== null && (
              <div className="fixed right-3 bottom-safe-offset-4 left-3 z-40 mx-auto flex max-w-lg items-center gap-2 rounded-2xl border border-cyan-300/50 bg-[#06182e]/92 px-3 py-2.5 shadow-2xl backdrop-blur">
                <StatusDot status={tourEmployee.status} live />
                <div className="min-w-0 flex-1">
                  <p className="truncate text-sm font-semibold">
                    巡视中 {tourIndex + 1}/{sceneEmployees.length} · {tourEmployee.name}
                    <span className="ml-2 text-xs font-medium" style={{ color: STATUS_META[tourEmployee.status].color }}>
                      {STATUS_META[tourEmployee.status].label}
                    </span>
                  </p>
                  <p className="truncate text-xs text-slate-300">
                    {FLOOR_META[tourEmployee.floor]?.label} · {tourEmployee.duty} · “{tourEmployee.task}”
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setTourIndex(null)}
                  className="shrink-0 rounded-lg bg-amber-400 px-3 py-1.5 text-xs font-bold text-amber-950"
                >
                  停止
                </button>
              </div>
            )}
          </section>
        )}

        <p className="mt-3 pb-2 text-center text-xs text-[var(--dim)]">
          拖动旋转 · 双指缩放 · 点机器人改任务
        </p>
      </main>

      {/* 名单视图 */}
      {sheet === "roster" && (
        <Sheet title={`数字员工（${employees.length} 人）`} onClose={() => setSheet(null)}>
          <RosterView employees={employees} onPick={openDetail} onNotice={setNotice} />
        </Sheet>
      )}

      {/* 卡点清单 */}
      {sheet === "blockers" && (
        <Sheet title={`卡点清单（${blockerCount}）`} onClose={() => setSheet(null)}>
          <BlockersView employees={employees} onPick={openDetail} />
        </Sheet>
      )}

      {/* 员工详情 */}
      {selected && (
        <Sheet
          title={`${selected.name} · ${FLOOR_META[selected.floor]?.label ?? ""}`}
          onClose={() => setSelectedName(null)}
        >
          <DetailForm
            key={selected.name}
            employee={selected}
            onDone={(msg) => {
              setSelectedName(null);
              setNotice(msg);
            }}
          />
        </Sheet>
      )}

      {notice && (
        <div
          role="status"
          className="fixed bottom-safe-offset-6 left-1/2 z-[60] -translate-x-1/2 rounded-full border border-cyan-300/40 bg-[#0a2038] px-4 py-2 text-sm shadow-2xl"
        >
          {notice}
        </div>
      )}
    </div>
    </XProvider>
  );
}

function EmployeeRow({ employee, onPick }: { employee: Employee; onPick: (name: string) => void }) {
  const color = STATUS_META[employee.status].color;
  return (
    <button
      type="button"
      onClick={() => onPick(employee.name)}
      aria-label={`${employee.name}，${STATUS_META[employee.status].label}，点开详情`}
      className="flex w-full items-center gap-2.5 rounded-2xl border border-[var(--border)] bg-[#0d1f38] px-3 py-2.5 text-left active:bg-[#122a4a]"
    >
      <StatusDot status={employee.status} live />
      <span className="min-w-0 flex-1">
        <span className="flex items-baseline gap-2">
          <span className="font-semibold">{employee.name}</span>
          <span className="text-[11px] text-[var(--dim)]">{FLOOR_META[employee.floor]?.label}</span>
          <span className="ml-auto shrink-0 text-xs font-medium" style={{ color }}>
            {STATUS_META[employee.status].label}
          </span>
        </span>
        <span className="mt-0.5 block truncate text-xs text-slate-300">
          {employee.duty} · “{employee.task}”
        </span>
      </span>
      <ChevronRight size={16} className="shrink-0 text-[var(--dim)]" />
    </button>
  );
}

function RosterView({
  employees,
  onPick,
  onNotice,
}: {
  employees: Employee[];
  onPick: (name: string) => void;
  onNotice: (msg: string) => void;
}) {
  const [showAdd, setShowAdd] = useState(false);
  return (
    <div className="flex flex-col gap-4">
      {STATUS_ORDER.map((status) => {
        const group = employees.filter((e) => e.status === status);
        if (group.length === 0) return null;
        return (
          <section key={status} aria-label={STATUS_META[status].label}>
            <h3 className="mb-2 flex items-center gap-2 text-sm font-semibold">
              <StatusDot status={status} live />
              {STATUS_META[status].label}
              <span className="font-mono text-[var(--dim)]">{group.length}</span>
            </h3>
            <div className="flex flex-col gap-2">
              {group.map((e) => (
                <EmployeeRow key={e.id} employee={e} onPick={onPick} />
              ))}
            </div>
          </section>
        );
      })}
      {employees.length === 0 && <p className="text-sm text-[var(--dim)]">还没有员工。</p>}

      {showAdd ? (
        <AddEmployeeForm
          onCancel={() => setShowAdd(false)}
          onDone={(msg) => {
            setShowAdd(false);
            onNotice(msg);
          }}
        />
      ) : (
        <button
          type="button"
          onClick={() => setShowAdd(true)}
          className="flex h-11 items-center justify-center gap-1.5 rounded-2xl border border-dashed border-cyan-300/50 text-sm font-medium text-cyan-200"
        >
          <Plus size={16} />
          新增数字员工
        </button>
      )}
    </div>
  );
}

function BlockersView({
  employees,
  onPick,
}: {
  employees: Employee[];
  onPick: (name: string) => void;
}) {
  const blocked = employees.filter((e) => e.status === "blocked");
  const pending = employees.filter((e) => e.status === "pending");
  if (blocked.length + pending.length === 0) {
    return <p className="py-4 text-center text-sm text-[var(--dim)]">目前没有卡点，全员推进中。</p>;
  }
  return (
    <div className="flex flex-col gap-4">
      {blocked.length > 0 && (
        <section aria-label="卡住">
          <h3 className="mb-2 flex items-center gap-2 text-sm font-semibold">
            <StatusDot status="blocked" />
            卡住 <span className="font-mono text-[var(--dim)]">{blocked.length}</span>
          </h3>
          <div className="flex flex-col gap-2">
            {blocked.map((e) => (
              <EmployeeRow key={e.id} employee={e} onPick={onPick} />
            ))}
          </div>
        </section>
      )}
      {pending.length > 0 && (
        <section aria-label="待拍板">
          <h3 className="mb-2 flex items-center gap-2 text-sm font-semibold">
            <StatusDot status="pending" />
            待拍板 <span className="font-mono text-[var(--dim)]">{pending.length}</span>
          </h3>
          <div className="flex flex-col gap-2">
            {pending.map((e) => (
              <EmployeeRow key={e.id} employee={e} onPick={onPick} />
            ))}
          </div>
        </section>
      )}
      <p className="text-xs text-[var(--dim)]">点任意一位可以改状态和当前任务。</p>
    </div>
  );
}

const inputClass =
  "w-full rounded-xl border border-[var(--border)] bg-[#081426] px-3 py-2.5 text-sm text-[var(--text)] outline-none focus:border-cyan-300/60";

function DetailForm({ employee, onDone }: { employee: Employee; onDone: (msg: string) => void }) {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<Status>(employee.status);
  const [task, setTask] = useState(employee.task);
  const [duty, setDuty] = useState(employee.duty);
  const [floor, setFloor] = useState(employee.floor);
  const [error, setError] = useState("");
  const [confirmDelete, setConfirmDelete] = useState(false);

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ["employees"] });

  const save = useMutation({
    mutationFn: () =>
      api.updateEmployee({ name: employee.name, status, task: task.trim(), duty: duty.trim(), floor }),
    onSuccess: (r) => {
      invalidate();
      if (r.ok) onDone(`已保存「${employee.name}」的状态`);
      else setError(r.message);
    },
    onError: () => setError("保存失败，请稍后再试"),
  });

  const remove = useMutation({
    mutationFn: () => api.removeEmployee({ name: employee.name }),
    onSuccess: (r) => {
      invalidate();
      if (r.ok) onDone(`已移除「${employee.name}」`);
      else setError(r.message);
    },
    onError: () => setError("移除失败，请稍后再试"),
  });

  const submit = () => {
    if (!task.trim()) {
      setError("当前任务不能为空");
      return;
    }
    if (!duty.trim()) {
      setError("职责不能为空");
      return;
    }
    setError("");
    save.mutate();
  };

  return (
    <div className="flex flex-col gap-4">
      <div className="flex items-center gap-3">
        <Robot status={status} chairman={floor === 3} seed={employee.id} />
        <div className="min-w-0">
          <p className="flex items-center gap-2 font-semibold">
            <StatusDot status={status} live />
            {employee.name}
            <span className="text-sm font-medium" style={{ color: STATUS_META[status].color }}>
              {STATUS_META[status].label}
            </span>
          </p>
          <p className="mt-0.5 text-xs text-[var(--dim)]">
            {FLOOR_META[floor]?.label} · 上次更新{" "}
            {new Date(employee.updatedAt).toLocaleString("zh-CN", {
              month: "numeric",
              day: "numeric",
              hour: "2-digit",
              minute: "2-digit",
            })}
          </p>
        </div>
      </div>

      <div>
        <span className="mb-2 block text-sm font-medium" id="detail-status-label">
          状态
        </span>
        <div className="grid grid-cols-4 gap-2" role="group" aria-labelledby="detail-status-label">
          {STATUS_ORDER.map((s) => (
            <button
              key={s}
              type="button"
              aria-pressed={status === s}
              onClick={() => setStatus(s)}
              className={`flex h-11 items-center justify-center gap-1.5 rounded-xl border text-sm ${
                status === s ? "font-bold" : "border-[var(--border)] text-slate-300"
              }`}
              style={
                status === s
                  ? {
                      borderColor: STATUS_META[s].color,
                      backgroundColor: `${STATUS_META[s].color}26`,
                      color: STATUS_META[s].color,
                    }
                  : undefined
              }
            >
              <StatusDot status={s} />
              {STATUS_META[s].label}
            </button>
          ))}
        </div>
      </div>

      <label className="block">
        <span className="mb-2 block text-sm font-medium">当前任务</span>
        <textarea
          aria-label="当前任务"
          value={task}
          onChange={(e) => setTask(e.target.value)}
          rows={3}
          className={`${inputClass} resize-none`}
          placeholder="一句当前在干什么 / 卡在哪"
        />
      </label>

      <div className="grid grid-cols-2 gap-3">
        <label className="block">
          <span className="mb-2 block text-sm font-medium">职责</span>
          <input
            aria-label="职责"
            value={duty}
            onChange={(e) => setDuty(e.target.value)}
            className={inputClass}
          />
        </label>
        <label className="block">
          <span className="mb-2 block text-sm font-medium">楼层</span>
          <select
            aria-label="楼层"
            value={floor}
            onChange={(e) => setFloor(Number(e.target.value))}
            className={inputClass}
          >
            <option value={1}>1楼求职</option>
            <option value={2}>2楼运营</option>
            <option value={3}>3楼董事长</option>
          </select>
        </label>
      </div>

      {error && (
        <p role="alert" className="text-sm text-red-300">
          {error}
        </p>
      )}

      <button
        type="button"
        onClick={submit}
        disabled={save.isPending}
        className="flex h-12 items-center justify-center gap-1.5 rounded-2xl bg-gradient-to-r from-cyan-300 to-sky-400 font-bold text-cyan-950 disabled:opacity-50"
      >
        <Check size={18} />
        {save.isPending ? "保存中…" : "保存状态"}
      </button>

      {confirmDelete ? (
        <div className="flex gap-2">
          <button
            type="button"
            onClick={() => remove.mutate()}
            disabled={remove.isPending}
            className="h-11 flex-1 rounded-2xl bg-red-500/90 font-semibold text-white disabled:opacity-50"
          >
            确认移除「{employee.name}」
          </button>
          <button
            type="button"
            onClick={() => setConfirmDelete(false)}
            className="h-11 flex-1 rounded-2xl border border-[var(--border)]"
          >
            取消
          </button>
        </div>
      ) : (
        <button
          type="button"
          onClick={() => setConfirmDelete(true)}
          className="flex h-10 items-center justify-center gap-1.5 text-sm text-red-300/80"
        >
          <Trash2 size={15} />
          移除这位员工
        </button>
      )}
    </div>
  );
}

function AddEmployeeForm({
  onCancel,
  onDone,
}: {
  onCancel: () => void;
  onDone: (msg: string) => void;
}) {
  const queryClient = useQueryClient();
  const [name, setName] = useState("");
  const [duty, setDuty] = useState("");
  const [task, setTask] = useState("");
  const [floor, setFloor] = useState(2);
  const [status, setStatus] = useState<Status>("working");
  const [error, setError] = useState("");

  const add = useMutation({
    mutationFn: () =>
      api.addEmployee({ name: name.trim(), floor, duty: duty.trim(), status, task: task.trim() }),
    onSuccess: (r) => {
      queryClient.invalidateQueries({ queryKey: ["employees"] });
      if (r.ok) onDone(`「${name.trim()}」已入职`);
      else setError(r.message);
    },
    onError: () => setError("新增失败，请稍后再试"),
  });

  const submit = () => {
    if (!name.trim()) return setError("名字不能为空");
    if (!duty.trim()) return setError("职责不能为空");
    if (!task.trim()) return setError("当前任务不能为空");
    setError("");
    add.mutate();
  };

  return (
    <section aria-label="新增数字员工" className="flex flex-col gap-3 rounded-2xl border border-cyan-300/30 bg-[#0d1f38] p-3">
      <h3 className="text-sm font-semibold">新增数字员工</h3>
      <label className="block">
        <span className="mb-1.5 block text-xs text-[var(--dim)]">名字</span>
        <input
          aria-label="新员工名字"
          value={name}
          onChange={(e) => setName(e.target.value)}
          className={inputClass}
          placeholder="如：价格巡检"
        />
      </label>
      <div className="grid grid-cols-2 gap-3">
        <label className="block">
          <span className="mb-1.5 block text-xs text-[var(--dim)]">楼层</span>
          <select
            aria-label="新员工楼层"
            value={floor}
            onChange={(e) => setFloor(Number(e.target.value))}
            className={inputClass}
          >
            <option value={1}>1楼求职</option>
            <option value={2}>2楼运营</option>
            <option value={3}>3楼董事长</option>
          </select>
        </label>
        <label className="block">
          <span className="mb-1.5 block text-xs text-[var(--dim)]">状态</span>
          <select
            aria-label="新员工状态"
            value={status}
            onChange={(e) => setStatus(e.target.value as Status)}
            className={inputClass}
          >
            {STATUS_ORDER.map((s) => (
              <option key={s} value={s}>
                {STATUS_META[s].label}
              </option>
            ))}
          </select>
        </label>
      </div>
      <label className="block">
        <span className="mb-1.5 block text-xs text-[var(--dim)]">职责</span>
        <input
          aria-label="新员工职责"
          value={duty}
          onChange={(e) => setDuty(e.target.value)}
          className={inputClass}
          placeholder="如：好价扫描"
        />
      </label>
      <label className="block">
        <span className="mb-1.5 block text-xs text-[var(--dim)]">当前任务</span>
        <input
          aria-label="新员工当前任务"
          value={task}
          onChange={(e) => setTask(e.target.value)}
          className={inputClass}
          placeholder="一句当前在干什么"
        />
      </label>
      {error && (
        <p role="alert" className="text-sm text-red-300">
          {error}
        </p>
      )}
      <div className="flex gap-2">
        <button
          type="button"
          onClick={submit}
          disabled={add.isPending}
          className="h-11 flex-1 rounded-2xl bg-gradient-to-r from-cyan-300 to-sky-400 font-bold text-cyan-950 disabled:opacity-50"
        >
          {add.isPending ? "入职中…" : "确认入职"}
        </button>
        <button
          type="button"
          onClick={onCancel}
          className="h-11 flex-1 rounded-2xl border border-[var(--border)]"
        >
          取消
        </button>
      </div>
    </section>
  );
}
