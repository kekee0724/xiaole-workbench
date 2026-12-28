package com.xiaole.workbench.executive.dto;

import java.util.Set;

public final class EmployeeDtos {
    public static final Set<String> STATUSES = Set.of("working", "pending", "blocked", "done");

    private EmployeeDtos() {}

    public record UpdateEmployeeRequest(String status, String task, String duty, Integer floor) {}

    public record AddEmployeeRequest(String name, Integer floor, String duty, String status, String task) {}

    public record EmployeeResult(boolean ok, String message, Object employee) {
        public static EmployeeResult success(String message, Object employee) {
            return new EmployeeResult(true, message, employee);
        }
        public static EmployeeResult failure(String message, Object employee) {
            return new EmployeeResult(false, message, employee);
        }
    }

    public record SeedResult(int seeded, long total) {}
}
