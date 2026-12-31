package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
public interface CollectedRecordRepository extends JpaRepository<CollectedRecord,Long>{ boolean existsByPipelineIdAndRecordHash(Long p,String h); long countByPipelineId(Long p);  void deleteByPipelineId(Long pipelineId); }
