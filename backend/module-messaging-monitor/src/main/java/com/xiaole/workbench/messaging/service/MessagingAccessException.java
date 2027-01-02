package com.xiaole.workbench.messaging.service;

/** 角色鉴权失败（控制器转为 HTTP 403）。 */
public class MessagingAccessException extends RuntimeException {

    public MessagingAccessException(String message) {
        super(message);
    }
}
