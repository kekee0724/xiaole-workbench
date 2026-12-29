import type { ComponentType } from "react";
import { ExecutiveBoard } from "./pages/executive/ExecutiveBoard";
import { LotteryBoard } from "./pages/lottery/LotteryBoard";

/** 模块注册表：应用壳按此表渲染菜单并切换已实现模块。 */
export interface WorkbenchModule {
  id: string;
  label: string;
  component: ComponentType;
}

/**
 * 新增模块时：在 src/pages/<module>/ 下实现页面，然后在此数组追加一项。
 * 未实现的模块不要注册到菜单，避免占位空页面；路线图见 README。
 */
export const MODULES: WorkbenchModule[] = [
  { id: "executive", label: "总裁看板", component: ExecutiveBoard },
  { id: "lottery", label: "抽奖看板", component: LotteryBoard },
];

export const DEFAULT_MODULE_ID = MODULES[0].id;
