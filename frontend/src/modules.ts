import type { ComponentType } from "react";
import { ExecutiveBoard } from "./pages/executive/ExecutiveBoard";
import { LotteryBoard } from "./pages/lottery/LotteryBoard";
import { KnowledgeBoard } from "./pages/knowledge/KnowledgeBoard";
import { RuleflowBoard } from "./pages/ruleflow/RuleflowBoard";
import { VectorBoard } from "./pages/vector/VectorBoard";
import { OutsourcingBoard } from "./pages/outsourcing/OutsourcingBoard";
import { AgentBoard } from "./pages/agent/AgentBoard";
import { MessagingBoard } from "./pages/messaging-monitor/MessagingBoard";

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
  { id: "knowledge", label: "知识库 RAG", component: KnowledgeBoard },
  { id: "ruleflow", label: "规则流程", component: RuleflowBoard },
  { id: "vector", label: "向量看板", component: VectorBoard },
  { id: "outsourcing", label: "外包看板", component: OutsourcingBoard },
  { id: "agent", label: "智能代理", component: AgentBoard },
  { id: "messaging-monitor", label: "微信看板", component: MessagingBoard },
];

export const DEFAULT_MODULE_ID = MODULES[0].id;
