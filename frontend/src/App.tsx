import { useEffect, useState } from "react";
import { ConfigProvider, Menu, theme } from "antd";
import { DEFAULT_MODULE_ID, MODULES } from "./modules";

function readHashModule(): string {
  const id = window.location.hash.replace(/^#\/?/, "");
  return MODULES.some((m) => m.id === id) ? id : DEFAULT_MODULE_ID;
}

/** xiaole-workbench 应用壳：顶部菜单切换已注册模块，支持 #/<module-id> 路由。 */
export function App() {
  const [activeId, setActiveId] = useState<string>(readHashModule);

  useEffect(() => {
    const onHashChange = () => setActiveId(readHashModule());
    window.addEventListener("hashchange", onHashChange);
    return () => window.removeEventListener("hashchange", onHashChange);
  }, []);

  const selectModule = (id: string) => {
    window.location.hash = `/${id}`;
    setActiveId(id);
  };

  const ActiveModule = MODULES.find((m) => m.id === activeId)?.component ?? MODULES[0].component;

  return (
    <ConfigProvider
      theme={{
        algorithm: theme.darkAlgorithm,
        token: {
          colorPrimary: "#22d3ee",
          colorBgContainer: "#081424",
          colorBorder: "#1e3a55",
          borderRadius: 10,
        },
        components: {
          Menu: {
            itemBg: "transparent",
            itemSelectedBg: "#10324a",
            itemColor: "#8fa6bd",
            itemSelectedColor: "#67e8f9",
            itemHoverBg: "#0c2437",
          },
        },
      }}
    >
      <div className="min-h-screen">
        <header className="sticky top-0 z-50 border-b border-[var(--border)] bg-[#050b18]/95 backdrop-blur">
          <div className="mx-auto flex h-11 w-full max-w-5xl items-center justify-between gap-2 px-3 sm:px-5">
            <div className="flex shrink-0 items-center gap-2">
              <span className="inline-flex h-6 w-6 items-center justify-center rounded-lg bg-gradient-to-br from-cyan-300 to-sky-500 text-[11px] font-black text-cyan-950">
                X
              </span>
              <span className="hidden text-sm font-bold tracking-wide text-[var(--text)] sm:inline">
                xiaole-workbench
              </span>
            </div>
            <Menu
              mode="horizontal"
              selectedKeys={[activeId]}
              items={MODULES.map((m) => ({
                key: m.id,
                label: m.label,
                style: { paddingInline: 8, marginInline: 0 },
              }))}
              onClick={({ key }) => selectModule(key)}
              style={{ borderBottom: "none", background: "transparent", minWidth: 0 }}
            />
          </div>
        </header>
        <main>
          <ActiveModule />
        </main>
      </div>
    </ConfigProvider>
  );
}
