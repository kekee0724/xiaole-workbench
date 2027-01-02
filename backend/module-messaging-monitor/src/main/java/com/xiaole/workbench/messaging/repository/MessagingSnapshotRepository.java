package com.xiaole.workbench.messaging.repository;

import com.xiaole.workbench.messaging.entity.MessagingSnapshot;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessagingSnapshotRepository extends JpaRepository<MessagingSnapshot, Long> {

    Optional<MessagingSnapshot> findTopByOrderByCapturedAtDescIdDesc();

    List<MessagingSnapshot> findByCapturedAtBefore(LocalDateTime cutoff);
}
