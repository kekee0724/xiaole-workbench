package com.xiaole.workbench.executive.repository;

import com.xiaole.workbench.executive.entity.Employee;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    Optional<Employee> findByName(String name);

    long countByFloor(Integer floor);

    List<Employee> findAllByOrderByFloorAscSortOrderAscIdAsc();
}
