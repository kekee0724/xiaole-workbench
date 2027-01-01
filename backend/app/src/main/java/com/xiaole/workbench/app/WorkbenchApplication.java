package com.xiaole.workbench.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * xiaole-workbench 唯一 Spring Boot 启动入口。
 * 扫描整个 com.xiaole.workbench 包，聚合 common、module-executive、module-lottery、
 * module-knowledge、module-ruleflow、module-vector 与各后续业务模块。
 */
@SpringBootApplication(scanBasePackages = "com.xiaole.workbench")
@EnableJpaRepositories(basePackages = "com.xiaole.workbench")
@EntityScan(basePackages = "com.xiaole.workbench")
public class WorkbenchApplication {
    public static void main(String[] args) {
        SpringApplication.run(WorkbenchApplication.class, args);
    }
}
