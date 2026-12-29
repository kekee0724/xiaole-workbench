package com.xiaole.workbench.knowledge.config;

import java.util.concurrent.Executor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** 知识库异步入库任务线程池（与业务请求隔离，便于限流与断点续跑）。 */
@Configuration
@EnableAsync
public class KnowledgeAsyncConfig {

    @Bean(name = "knowledgeIngestionExecutor")
    public Executor knowledgeIngestionExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(64);
        executor.setThreadNamePrefix("knowledge-ingest-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.initialize();
        return executor;
    }
}
