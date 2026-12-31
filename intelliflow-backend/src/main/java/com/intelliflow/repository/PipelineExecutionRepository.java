package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface PipelineExecutionRepository extends JpaRepository<PipelineExecution,Long>{
 List<PipelineExecution> findTop50ByPipelineOwnerIdOrderByStartedAtDesc(Long ownerId);
 List<PipelineExecution> findByPipelineOwnerIdOrderByStartedAtDesc(Long ownerId);
 List<PipelineExecution> findByPipelineIdOrderByStartedAtDesc(Long id);
 long countByPipelineOwnerIdAndStatus(Long ownerId,String status);
 void deleteByPipelineId(Long pipelineId);
}
