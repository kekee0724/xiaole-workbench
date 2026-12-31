package com.xiaole.workbench.outsourcing.repository;

import com.xiaole.workbench.outsourcing.entity.OutsourcingRecord;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OutsourcingRepository extends JpaRepository<OutsourcingRecord, Long> {

    /** 按发生日期、时间、id 倒序（时间为空的排在同日最后）。 */
    List<OutsourcingRecord> findAllByOrderByOccurredDateDescOccurredTimeDescIdDesc(Pageable pageable);

    List<OutsourcingRecord> findAllByOrderByOccurredDateDescOccurredTimeDescIdDesc();
}
