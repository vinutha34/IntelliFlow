package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface AiMessageRepository extends JpaRepository<AiMessage,Long>{
 List<AiMessage> findByConversationIdOrderByCreatedAtAsc(Long id);
 void deleteByConversationId(Long conversationId);
}
