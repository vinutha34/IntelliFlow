package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface CollectedRecordRepository extends JpaRepository<CollectedRecord,Long>{
 boolean existsByPipelineIdAndRecordHash(Long p,String h);
 long countByPipelineId(Long p);
 long countByPipelineOwnerId(Long ownerId);
 List<CollectedRecord> findByPipelineOwnerIdOrderByCollectedAtDesc(Long ownerId);
 void deleteByPipelineId(Long pipelineId);
}
