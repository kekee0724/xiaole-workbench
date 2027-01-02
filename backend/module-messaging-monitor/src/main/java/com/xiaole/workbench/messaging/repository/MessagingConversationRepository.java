package com.xiaole.workbench.messaging.repository;

import com.xiaole.workbench.messaging.entity.MessagingConversation;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessagingConversationRepository extends JpaRepository<MessagingConversation, Long> {

    List<MessagingConversation> findBySnapshotIdOrderBySortOrderAscIdAsc(Long snapshotId);

    List<MessagingConversation> findBySnapshotIdIn(Collection<Long> snapshotIds);
}
