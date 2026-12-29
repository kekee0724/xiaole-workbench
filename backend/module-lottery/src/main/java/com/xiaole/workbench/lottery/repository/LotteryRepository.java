package com.xiaole.workbench.lottery.repository;

import com.xiaole.workbench.lottery.entity.LotteryEntry;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LotteryRepository extends JpaRepository<LotteryEntry, Long> {
    List<LotteryEntry> findAllByOrderByUpdatedAtDescIdDesc();

    /** 业务联动：同一平台+同一活动重复参与判定。 */
    long countByPlatformAndOrganizerAndTitle(String platform, String organizer, String title);
}
