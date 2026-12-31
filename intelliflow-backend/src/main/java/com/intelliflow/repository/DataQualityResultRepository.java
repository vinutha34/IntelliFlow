package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface DataQualityResultRepository extends JpaRepository<DataQualityResult,Long>{
 List<DataQualityResult> findTop50ByPipelineOwnerIdOrderByCreatedAtDesc(Long ownerId);
 void deleteByPipelineId(Long pipelineId);
}
