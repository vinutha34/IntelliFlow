package com.intelliflow.repository;
import com.intelliflow.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface PipelineRepository extends JpaRepository<Pipeline,Long>{
 List<Pipeline> findByEnabledTrue(); // scheduler only (all owners, due pipelines)
 List<Pipeline> findByOwnerIdOrderByIdAsc(Long ownerId);
 Optional<Pipeline> findByIdAndOwnerId(Long id,Long ownerId);
 long countByOwnerId(Long ownerId);
 long countByOwnerIdAndEnabled(Long ownerId,boolean enabled);
 boolean existsByOwnerIdAndName(Long ownerId,String name);
}
