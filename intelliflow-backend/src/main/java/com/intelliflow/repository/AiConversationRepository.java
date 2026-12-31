package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface AiConversationRepository extends JpaRepository<AiConversation,Long>{
 Optional<AiConversation> findByIdAndOwnerId(Long id,Long ownerId);
 List<AiConversation> findByOwnerId(Long ownerId);
}
