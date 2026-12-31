package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface PipelineExecutionRepository extends JpaRepository<PipelineExecution,Long>{ List<PipelineExecution> findTop50ByOrderByStartedAtDesc(); List<PipelineExecution> findByPipelineIdOrderByStartedAtDesc(Long id); long countByStatus(String s);  void deleteByPipelineId(Long pipelineId); }
