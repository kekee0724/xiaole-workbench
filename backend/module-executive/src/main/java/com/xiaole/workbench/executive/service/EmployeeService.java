package com.xiaole.workbench.executive.service;

import com.xiaole.workbench.executive.dto.EmployeeDtos;
import com.xiaole.workbench.executive.entity.Employee;
import com.xiaole.workbench.executive.repository.EmployeeRepository;
import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;

@Service
public class EmployeeService {
    private final EmployeeRepository repository;
    private final DataSource dataSource;

    public EmployeeService(EmployeeRepository repository, DataSource dataSource) {
        this.repository = repository;
        this.dataSource = dataSource;
    }

    /** schema.sql 已由 Spring SQL init 在 JPA 之前执行；此处仅在空表时灌入 15 人演示数据。 */
    @PostConstruct
    public void initialize() throws IOException {
        long total = repository.count();
        if (total == 0) {
            runScript("db/seed.sql");
            System.out.println("[module-executive] initialized employees from db/seed.sql: "
                    + repository.count());
        } else {
            System.out.println("[module-executive] employees already present: " + total);
        }
    }

    private void runScript(String location) {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
        populator.addScript(new ClassPathResource(location));
        populator.execute(dataSource);
    }

    public List<Employee> list() {
        return repository.findAllByOrderByFloorAscSortOrderAscIdAsc();
    }

    public Employee findByName(String name) {
        return repository.findByName(name).orElse(null);
    }

    @Transactional
    public EmployeeDtos.EmployeeResult update(String name, EmployeeDtos.UpdateEmployeeRequest req) {
        Optional<Employee> found = repository.findByName(name);
        if (found.isEmpty()) {
            return EmployeeDtos.EmployeeResult.failure("没有找到员工「" + name + "」", null);
        }
        Employee existing = found.get();
        if (req.status() != null) {
            validateStatus(req.status());
            existing.setStatus(req.status());
        }
        if (req.task() != null) {
            validateText("当前任务", req.task(), 200);
            existing.setTask(req.task().trim());
        }
        if (req.duty() != null) {
            validateText("职责", req.duty(), 60);
            existing.setDuty(req.duty().trim());
        }
        if (req.floor() != null) {
            validateFloor(req.floor());
            existing.setFloor(req.floor());
        }
        Employee saved = repository.save(existing);
        return EmployeeDtos.EmployeeResult.success("已更新「" + name + "」", saved);
    }

    @Transactional
    public EmployeeDtos.EmployeeResult add(EmployeeDtos.AddEmployeeRequest req) {
        validateText("名字", req.name(), 40);
        validateText("职责", req.duty(), 60);
        validateText("当前任务", req.task(), 200);
        validateStatus(req.status());
        validateFloor(req.floor());
        String name = req.name().trim();
        Optional<Employee> existing = repository.findByName(name);
        if (existing.isPresent()) {
            return EmployeeDtos.EmployeeResult.failure("员工「" + name + "」已存在", existing.get());
        }
        Employee employee = new Employee();
        employee.setName(name);
        employee.setFloor(req.floor());
        employee.setDuty(req.duty().trim());
        employee.setStatus(req.status());
        employee.setTask(req.task().trim());
        employee.setSortOrder((int) repository.countByFloor(req.floor()));
        Employee saved = repository.save(employee);
        return EmployeeDtos.EmployeeResult.success("已新增「" + name + "」", saved);
    }

    @Transactional
    public EmployeeDtos.EmployeeResult remove(String name) {
        Optional<Employee> existing = repository.findByName(name);
        if (existing.isEmpty()) {
            return EmployeeDtos.EmployeeResult.failure("没有找到员工「" + name + "」", null);
        }
        repository.delete(existing.get());
        return EmployeeDtos.EmployeeResult.success("已移除「" + name + "」", null);
    }

    /** 空表时才灌入演示数据；已有数据不覆盖。 */
    @Transactional
    public synchronized EmployeeDtos.SeedResult seedIfEmpty() {
        long total = repository.count();
        if (total > 0) {
            return new EmployeeDtos.SeedResult(0, total);
        }
        runScript("db/seed.sql");
        long after = repository.count();
        return new EmployeeDtos.SeedResult((int) after, after);
    }

    private static void validateStatus(String status) {
        if (!EmployeeDtos.STATUSES.contains(status)) {
            throw new IllegalArgumentException("status 必须是 working / pending / blocked / done 之一");
        }
    }

    private static void validateFloor(Integer floor) {
        if (floor == null || floor < 1 || floor > 3) {
            throw new IllegalArgumentException("floor 必须是 1 / 2 / 3 之一");
        }
    }

    private static void validateText(String label, String value, int maxLength) {
        if (!StringUtils.hasText(value) || value.trim().length() > maxLength) {
            throw new IllegalArgumentException(label + "不能为空且长度不超过 " + maxLength);
        }
    }
}
