package com.xiaole.workbench.messaging.repository;

import com.xiaole.workbench.messaging.entity.MessagingMessage;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessagingMessageRepository extends JpaRepository<MessagingMessage, Long> {

    List<MessagingMessage> findByConversationIdOrderBySortOrderAscIdAsc(Long conversationId);

    List<MessagingMessage> findByConversationIdInOrderBySortOrderAscIdAsc(Collection<Long> conversationIds);
}
