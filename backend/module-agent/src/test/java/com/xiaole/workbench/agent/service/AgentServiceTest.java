package com.xiaole.workbench.agent.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.xiaole.workbench.agent.dto.AgentDtos.AskInput;
import com.xiaole.workbench.agent.dto.AgentDtos.AskResult;
import com.xiaole.workbench.agent.entity.AgentApplication;
import com.xiaole.workbench.agent.entity.AgentRun;
import com.xiaole.workbench.agent.repository.AgentApplicationRepository;
import com.xiaole.workbench.agent.repository.AgentRunRepository;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * Boot 4.2 + Spring AI Agent 0.8.1 实验版接入验证：
 * graph 真实走 ModelGraphAgent/ToolCallLoop，plain 真实走 ChatClient，
 * 两者共用 ScriptedChatModel 离线脚本与 @Tool 工具，答复等价。
 */
class AgentServiceTest {

    private AgentService service;

    @BeforeEach
    void setUp() throws Exception {
        AgentApplicationRepository applications = mock(AgentApplicationRepository.class);
        AgentRunRepository runs = mock(AgentRunRepository.class);
        AgentApplication demo = new AgentApplication();
        demo.setCompany("示例金融科技");
        demo.setRole("Java 后端开发");
        demo.setStatus("一面已通过");
        demo.setNextStep("等待二面时间通知（演示）");
        when(applications.findAllByOrderByIdAsc()).thenReturn(List.of(demo));
        AtomicLong ids = new AtomicLong();
        when(runs.save(any(AgentRun.class)))
                .thenAnswer(
                        invocation -> {
                            AgentRun run = invocation.getArgument(0);
                            Field id = AgentRun.class.getDeclaredField("id");
                            id.setAccessible(true);
                            id.set(run, ids.incrementAndGet());
                            return run;
                        });
        service = new AgentService(applications, runs, JsonMapper.builder().build());
    }

    @Test
    void graphAndPlainUseRealFrameworksWithEquivalentAnswers() {
        AskResult graph = service.ask(new AskInput("示例金融科技投递到哪一步了？", "graph"));
        AskResult plain = service.ask(new AskInput("示例金融科技投递到哪一步了？", "plain"));

        assertThat(graph.answer()).isEqualTo(plain.answer()).contains("一面已通过");
        assertThat(graph.toolCalls()).isEqualTo(1);
        assertThat(plain.toolCalls()).isEqualTo(1);
        assertThat(graph.run().trace())
                .extracting(step -> step.title())
                .containsExactly("node:model 决策", "node:tool 执行", "node:model 生成答复");
        assertThat(plain.run().trace())
                .extracting(step -> step.title())
                .containsExactly("chatclient:model", "chatclient:tool-loop", "chatclient:final");
        assertThat(graph.run().trace().get(1).detail()).contains("getApplicationStatus 真实查库返回");
    }

    @Test
    void listQuestionCallsListToolAndNoMatchCallsNoTool() {
        AskResult list = service.ask(new AskInput("全部投递有哪些？", "graph"));
        AskResult noMatch = service.ask(new AskInput("今天天气怎么样？", "plain"));

        assertThat(list.toolCalls()).isEqualTo(1);
        assertThat(list.answer()).contains("共 1 条投递", "示例金融科技");
        assertThat(noMatch.toolCalls()).isZero();
        assertThat(noMatch.answer()).contains("没有查到对应的投递记录");
    }
}
