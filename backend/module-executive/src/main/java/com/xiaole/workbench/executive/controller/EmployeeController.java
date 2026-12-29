package com.xiaole.workbench.executive.controller;

import com.xiaole.workbench.executive.dto.EmployeeDtos;
import com.xiaole.workbench.executive.service.EmployeeService;
import com.xiaole.workbench.executive.service.ExecutiveOverdueService;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/employees")
public class EmployeeController {
    private final EmployeeService service;
    private final ExecutiveOverdueService overdueService;

    public EmployeeController(EmployeeService service, ExecutiveOverdueService overdueService) {
        this.service = service;
        this.overdueService = overdueService;
    }

    /** listEmployees */
    @GetMapping
    public Map<String, Object> listEmployees() {
        return Map.of("employees", service.list());
    }

    /** updateEmployee */
    @PutMapping("/{name}")
    public EmployeeDtos.EmployeeResult updateEmployee(
            @PathVariable String name, @RequestBody EmployeeDtos.UpdateEmployeeRequest request) {
        return service.update(name, request);
    }

    /** addEmployee */
    @PostMapping
    public EmployeeDtos.EmployeeResult addEmployee(@RequestBody EmployeeDtos.AddEmployeeRequest request) {
        return service.add(request);
    }

    /** removeEmployee */
    @DeleteMapping("/{name}")
    public EmployeeDtos.EmployeeResult removeEmployee(@PathVariable String name) {
        return service.remove(name);
    }

    /** 业务联动：员工任务超时规则判定并触发催办流程 */
    @PostMapping("/{name}/check-overdue")
    public Map<String, Object> checkOverdue(@PathVariable String name) {
        return overdueService.checkOverdue(name);
    }

    /** seedInitialEmployees */
    @PostMapping("/seed")
    public EmployeeDtos.SeedResult seedInitialEmployees() {
        return service.seedIfEmpty();
    }
}
