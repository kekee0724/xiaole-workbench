package com.xiaole.workbench.executive.controller;

import com.xiaole.workbench.executive.dto.EmployeeDtos;
import com.xiaole.workbench.executive.service.EmployeeService;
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

    public EmployeeController(EmployeeService service) {
        this.service = service;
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

    /** seedInitialEmployees */
    @PostMapping("/seed")
    public EmployeeDtos.SeedResult seedInitialEmployees() {
        return service.seedIfEmpty();
    }
}
