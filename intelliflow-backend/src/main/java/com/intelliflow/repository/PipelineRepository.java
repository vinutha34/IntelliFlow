package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface PipelineRepository extends JpaRepository<Pipeline,Long>{ List<Pipeline> findByEnabledTrue(); long countByEnabled(boolean e); boolean existsByName(String name); }
