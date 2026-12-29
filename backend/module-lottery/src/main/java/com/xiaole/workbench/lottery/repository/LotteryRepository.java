package com.xiaole.workbench.lottery.repository;

import com.xiaole.workbench.lottery.entity.LotteryEntry;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LotteryRepository extends JpaRepository<LotteryEntry, Long> {
    List<LotteryEntry> findAllByOrderByUpdatedAtDescIdDesc();
}
