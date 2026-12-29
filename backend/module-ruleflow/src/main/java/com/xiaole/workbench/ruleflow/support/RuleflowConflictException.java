package com.xiaole.workbench.ruleflow.support;

/** 并发审批冲突（乐观锁）或非法状态流转异常，控制器映射为 HTTP 409。 */
public class RuleflowConflictException extends RuntimeException {
    public RuleflowConflictException(String message) {
        super(message);
    }
}
