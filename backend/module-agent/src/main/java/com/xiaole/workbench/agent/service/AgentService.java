package com.xiaole.workbench.agent.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xiaole.workbench.agent.dto.AgentDtos.ApplicationInput;
import com.xiaole.workbench.agent.dto.AgentDtos.ApplicationOut;
import com.xiaole.workbench.agent.dto.AgentDtos.ApplicationsResult;
import com.xiaole.workbench.agent.dto.AgentDtos.AskInput;
import com.xiaole.workbench.agent.dto.AgentDtos.AskResult;
import com.xiaole.workbench.agent.dto.AgentDtos.DeleteResult;
import com.xiaole.workbench.agent.dto.AgentDtos.ModeInfo;
import com.xiaole.workbench.agent.dto.AgentDtos.Overview;
import com.xiaole.workbench.agent.dto.AgentDtos.RunOut;
import com.xiaole.workbench.agent.dto.AgentDtos.RunsResult;
import com.xiaole.workbench.agent.dto.AgentDtos.SeedResult;
import com.xiaole.workbench.agent.dto.AgentDtos.ToolInfo;
import com.xiaole.workbench.agent.dto.AgentDtos.TraceStep;
import com.xiaole.workbench.agent.entity.AgentApplication;
import com.xiaole.workbench.agent.entity.AgentRun;
import com.xiaole.workbench.agent.repository.AgentApplicationRepository;
import com.xiaole.workbench.agent.repository.AgentRunRepository;
import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 智能代理业务逻辑：离线脚本模型 + 工具调用环 + trace。
 *
 * <p>诚实边界：原样例是 Spring Boot 4.2.1 + Spring AI 2.1.1 + 实验性
 * Spring AI Agent 0.8.1（ModelGraphAgent / ToolCallLoop + ScriptedChatModel
 * 离线脚本模型）。本工作台是 Spring Boot 3.5.6 / Java 17，与实验性 Agent
 * 不兼容，故不硬塞依赖、不声称已接入 Spring AI Agent；这里用确定性规则
 * 模拟脚本模型的决策（问题含公司名调 getApplicationStatus、含「全部/列表/
 * 哪些」调 listApplications、否则不调工具），工具真实查 MySQL，答复由工具
 * 结果拼装。无真实 LLM、无 API Key、不联网。
 *
 * <p>两种模式答复内容等价，区别只在 trace 呈现：graph 模式把模型决策 /
 * 工具执行 / 生成答复拆成显式节点（node:model / node:tool），plain 模式
 * 模拟普通 ChatClient 把工具调用环藏在客户端内部（chatclient:*）。
 */
@Service
public class AgentService {

    static final String MODE_GRAPH = "graph";
    static final String MODE_PLAIN = "plain";

    private static final List<ToolInfo> TOOLS =
            List.of(
                    new ToolInfo(
                            "getApplicationStatus",
                            "按公司名查询一条投递的岗位、当前状态与下一步",
                            "company: string（公司名，须与投递列表中的公司一致）"),
                    new ToolInfo(
                            "listApplications",
                            "列出全部投递及各自状态，用于汇总类问题",
                            "无参数"));

    private static final List<ModeInfo> MODES =
            List.of(
                    new ModeInfo(
                            MODE_GRAPH,
                            "图式 Agent（graph）",
                            "模型决策、工具执行、生成答复是显式节点（node:model / node:tool），"
                                    + "trace 可观测，节点之间可挂检查点与人工介入；对应原样例的 ModelGraphAgent 思路。"),
                    new ModeInfo(
                            MODE_PLAIN,
                            "普通 ChatClient（plain）",
                            "工具调用环隐藏在 ChatClient 内部（chatclient:tool-loop），"
                                    + "调用方只看到最终答复；对应原样例的普通 ChatClient 工具调用对照。"));

    private final AgentApplicationRepository applicationRepository;
    private final AgentRunRepository runRepository;
    private final ObjectMapper objectMapper;

    public AgentService(
            AgentApplicationRepository applicationRepository,
            AgentRunRepository runRepository,
            ObjectMapper objectMapper) {
        this.applicationRepository = applicationRepository;
        this.runRepository = runRepository;
        this.objectMapper = objectMapper;
    }

    /** schema.sql 已由 Spring SQL init 在 JPA 之前执行；此处仅在空表时灌入演示数据。 */
    @PostConstruct
    public void initialize() {
        SeedResult result = seedIfEmpty();
        if (result.seeded() > 0) {
            System.out.println("[module-agent] initialized demo applications: " + result.seeded());
        } else {
            System.out.println("[module-agent] applications already present: " + result.total());
        }
    }

    public Overview overview() {
        List<AgentRun> runs = runRepository.findAllByOrderByIdAsc();
        return new Overview(
                applicationRepository.count(),
                runs.size(),
                runs.stream().filter(r -> MODE_GRAPH.equals(r.getMode())).count(),
                runs.stream().filter(r -> MODE_PLAIN.equals(r.getMode())).count(),
                runs.stream().mapToLong(AgentRun::getToolCalls).sum(),
                runs.stream().filter(r -> r.getMatchedCompany() != null).count(),
                TOOLS,
                MODES);
    }

    public ApplicationsResult listApplications() {
        return new ApplicationsResult(
                applicationRepository.findAllByOrderByIdAsc().stream()
                        .map(ApplicationOut::from)
                        .toList());
    }

    @Transactional
    public ApplicationOut addApplication(ApplicationInput input) {
        String company = requireText(input.getCompany(), "company", 100);
        String role = requireText(input.getRole(), "role", 100);
        String status = requireText(input.getStatus(), "status", 100);
        String nextStep = optionalText(input.getNextStep(), "nextStep", 500);
        if (applicationRepository.existsByCompany(company)) {
            throw new IllegalArgumentException("公司已存在：" + company);
        }
        AgentApplication app = new AgentApplication();
        app.setCompany(company);
        app.setRole(role);
        app.setStatus(status);
        app.setNextStep(nextStep);
        return ApplicationOut.from(applicationRepository.save(app));
    }

    @Transactional
    public ApplicationOut updateApplication(long id, ApplicationInput input) {
        AgentApplication app =
                applicationRepository
                        .findById(id)
                        .orElseThrow(() -> new IllegalArgumentException("找不到这条投递记录"));
        if (input.isCompanyPresent()) {
            String company = requireText(input.getCompany(), "company", 100);
            if (!company.equals(app.getCompany())
                    && applicationRepository.existsByCompany(company)) {
                throw new IllegalArgumentException("公司已存在：" + company);
            }
            app.setCompany(company);
        }
        if (input.isRolePresent()) {
            app.setRole(requireText(input.getRole(), "role", 100));
        }
        if (input.isStatusPresent()) {
            app.setStatus(requireText(input.getStatus(), "status", 100));
        }
        if (input.isNextStepPresent()) {
            app.setNextStep(optionalText(input.getNextStep(), "nextStep", 500));
        }
        return ApplicationOut.from(applicationRepository.save(app));
    }

    @Transactional
    public DeleteResult deleteApplication(long id) {
        if (!applicationRepository.existsById(id)) {
            return new DeleteResult(false, id);
        }
        applicationRepository.deleteById(id);
        return new DeleteResult(true, id);
    }

    /**
     * 提问：离线脚本模型按确定性规则决策是否调用工具，工具真实查库，
     * 答复由工具结果拼装；每次运行落 agent_runs 并返回含 trace 的运行记录。
     */
    @Transactional
    public AskResult ask(AskInput input) {
        String question = requireText(input == null ? null : input.question(), "question", 500);
        String mode = normalizeMode(input == null ? null : input.mode());
        boolean graph = MODE_GRAPH.equals(mode);

        List<AgentApplication> applications = applicationRepository.findAllByOrderByIdAsc();
        AgentApplication matched =
                applications.stream()
                        .filter(a -> question.contains(a.getCompany()))
                        .findFirst()
                        .orElse(null);
        boolean wantsList =
                matched == null
                        && (question.contains("全部")
                                || question.contains("列表")
                                || question.contains("哪些"));

        List<TraceStep> trace = new ArrayList<>();
        String answer;
        int toolCalls;
        String matchedCompany = null;

        if (matched != null) {
            matchedCompany = matched.getCompany();
            toolCalls = 1;
            String toolResult =
                    matched.getCompany()
                            + " / "
                            + matched.getRole()
                            + " / "
                            + matched.getStatus()
                            + " / 下一步："
                            + displayNextStep(matched);
            trace.add(
                    step(
                            trace,
                            "model",
                            graph ? "node:model 决策" : "chatclient:model",
                            "离线脚本模型解析问题，命中公司「"
                                    + matchedCompany
                                    + "」，决定调用工具 getApplicationStatus(company=\""
                                    + matchedCompany
                                    + "\")"));
            trace.add(
                    step(
                            trace,
                            "tool",
                            graph ? "node:tool 执行" : "chatclient:tool-loop",
                            "工具 getApplicationStatus 真实查库返回：" + toolResult));
            answer =
                    "「"
                            + matched.getCompany()
                            + "」投递的是「"
                            + matched.getRole()
                            + "」，当前状态："
                            + matched.getStatus()
                            + "。下一步："
                            + displayNextStep(matched)
                            + "。";
        } else if (wantsList) {
            toolCalls = 1;
            String summary =
                    applications.isEmpty()
                            ? "当前没有投递记录"
                            : "共 "
                                    + applications.size()
                                    + " 条投递："
                                    + String.join(
                                            "；",
                                            applications.stream()
                                                    .map(
                                                            a ->
                                                                    a.getCompany()
                                                                            + "（"
                                                                            + a.getRole()
                                                                            + "，"
                                                                            + a.getStatus()
                                                                            + "）")
                                                    .toList());
            trace.add(
                    step(
                            trace,
                            "model",
                            graph ? "node:model 决策" : "chatclient:model",
                            "离线脚本模型解析问题，识别为汇总类问题，决定调用工具 listApplications()"));
            trace.add(
                    step(
                            trace,
                            "tool",
                            graph ? "node:tool 执行" : "chatclient:tool-loop",
                            "工具 listApplications 真实查库返回：" + summary));
            answer = summary + "。";
        } else {
            toolCalls = 0;
            String examples =
                    applications.isEmpty()
                            ? "可以先在投递列表里新增一条投递，再问它的进度。"
                            : "可以这样问：「"
                                    + applications.get(0).getCompany()
                                    + "投递到哪一步了？」或「全部投递有哪些？」。";
            trace.add(
                    step(
                            trace,
                            "model",
                            graph ? "node:model 决策" : "chatclient:model",
                            "离线脚本模型解析问题，未命中任何公司名，也不是汇总类问题，决定不调用工具"));
            answer = "没有查到对应的投递记录。" + examples;
        }

        trace.add(
                step(
                        trace,
                        "final",
                        graph ? "node:model 生成答复" : "chatclient:final",
                        "脚本模型根据"
                                + (toolCalls > 0 ? "工具结果" : "决策结果")
                                + "拼装答复（离线脚本模型，无真实 LLM）"));

        AgentRun run = new AgentRun();
        run.setMode(mode);
        run.setQuestion(question);
        run.setMatchedCompany(matchedCompany);
        run.setAnswer(truncate(answer, 2000));
        run.setToolCalls(toolCalls);
        run.setTraceJson(writeTrace(trace));
        AgentRun saved = runRepository.save(run);
        return new AskResult(RunOut.from(saved, trace), saved.getAnswer(), toolCalls, matchedCompany);
    }

    public RunsResult listRuns(int limit) {
        if (limit < 1 || limit > 200) {
            throw new IllegalArgumentException("limit 范围 1..200");
        }
        return new RunsResult(
                runRepository.findAllByOrderByIdDesc(PageRequest.of(0, limit)).stream()
                        .map(r -> RunOut.from(r, readTrace(r.getTraceJson())))
                        .toList());
    }

    @Transactional
    public DeleteResult deleteRun(long id) {
        if (!runRepository.existsById(id)) {
            return new DeleteResult(false, id);
        }
        runRepository.deleteById(id);
        return new DeleteResult(true, id);
    }

    /**
     * 幂等 seed：投递表为空时灌入 6 条全虚构演示投递（seeded 为本次灌入条数，
     * 非空时 seeded=0、不覆盖已有数据）；运行表为空时用同一 ask 逻辑真实生成
     * 4 条演示运行记录（graph / plain 各 2 条）。total 为投递总数。
     */
    @Transactional
    public SeedResult seedIfEmpty() {
        int seeded = 0;
        if (applicationRepository.count() == 0) {
            List<AgentApplication> demo = demoApplications();
            applicationRepository.saveAll(demo);
            seeded = demo.size();
        }
        if (runRepository.count() == 0 && applicationRepository.count() > 0) {
            ask(new AskInput("示例金融科技投递到哪一步了？", MODE_GRAPH));
            ask(new AskInput("示例银行科技投递到哪一步了？", MODE_PLAIN));
            ask(new AskInput("全部投递有哪些？", MODE_GRAPH));
            ask(new AskInput("示例云厂商投递到哪一步了？", MODE_PLAIN));
        }
        return new SeedResult(seeded, applicationRepository.count());
    }

    /** 6 条全虚构演示投递：公司、岗位、状态、下一步均为通用演示文案。 */
    private List<AgentApplication> demoApplications() {
        String[][] rows = {
            {"示例金融科技", "Java 后端开发", "一面已通过", "等待二面时间通知，提前准备项目复盘（演示）"},
            {"示例银行科技", "全栈开发", "在线测评待完成", "在截止前完成在线测评（演示）"},
            {"示例云厂商", "平台开发工程师", "二面待安排", "等待面试官档期确认（演示）"},
            {"示例零售集团", "后端开发工程师", "简历筛选中", "等待简历筛选结果通知（演示）"},
            {"示例医疗科技", "AI 应用开发", "已收到意向沟通", "回复意向沟通，确认岗位细节（演示）"},
            {"示例物流平台", "服务端开发", "已投递等待通知", "等待投递结果通知（演示）"},
        };
        List<AgentApplication> list = new ArrayList<>();
        for (String[] row : rows) {
            AgentApplication app = new AgentApplication();
            app.setCompany(row[0]);
            app.setRole(row[1]);
            app.setStatus(row[2]);
            app.setNextStep(row[3]);
            list.add(app);
        }
        return list;
    }

    private String normalizeMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return MODE_GRAPH;
        }
        String normalized = mode.trim();
        if (!MODE_GRAPH.equals(normalized) && !MODE_PLAIN.equals(normalized)) {
            throw new IllegalArgumentException("mode 只允许 graph 或 plain");
        }
        return normalized;
    }

    private TraceStep step(List<TraceStep> trace, String kind, String title, String detail) {
        return new TraceStep(trace.size() + 1, kind, title, detail);
    }

    private String displayNextStep(AgentApplication app) {
        return app.getNextStep() == null || app.getNextStep().isBlank()
                ? "暂无记录"
                : app.getNextStep();
    }

    private String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " 必填");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(field + " 长度不能超过 " + maxLength);
        }
        return trimmed;
    }

    private String optionalText(String value, String field, int maxLength) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new IllegalArgumentException(field + " 长度不能超过 " + maxLength);
        }
        return trimmed;
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private String writeTrace(List<TraceStep> trace) {
        try {
            return objectMapper.writeValueAsString(trace);
        } catch (Exception e) {
            throw new IllegalStateException("trace 序列化失败", e);
        }
    }

    private List<TraceStep> readTrace(String traceJson) {
        try {
            return objectMapper.readValue(traceJson, new TypeReference<List<TraceStep>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
