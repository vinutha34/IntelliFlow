package com.intelliflow.service;
import com.intelliflow.dto.Dtos.*;
import com.intelliflow.entity.Pipeline;
import com.intelliflow.repository.CollectedRecordRepository;
import com.intelliflow.repository.DataQualityResultRepository;
import com.intelliflow.repository.PipelineExecutionRepository;
import com.intelliflow.repository.PipelineRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime; import java.util.List;
@Service
public class PipelineService {
 private final PipelineRepository repo;
 private final CollectedRecordRepository records;
 private final DataQualityResultRepository quality;
 private final PipelineExecutionRepository executions;
 private final CurrentUser currentUser;
 public PipelineService(PipelineRepository r,CollectedRecordRepository records,
   DataQualityResultRepository quality,PipelineExecutionRepository executions,CurrentUser currentUser){
   repo=r;this.records=records;this.quality=quality;this.executions=executions;this.currentUser=currentUser; }
 public List<Pipeline> list(){return repo.findByOwnerIdOrderByIdAsc(currentUser.id());}
 public Pipeline get(Long id){return repo.findByIdAndOwnerId(id,currentUser.id())
   .orElseThrow(()->new IllegalArgumentException("Pipeline not found: "+id));}
 public Pipeline create(PipelineRequest r){ var p=new Pipeline(); p.setOwner(currentUser.require()); apply(p,r); return repo.save(p); }
 public Pipeline update(Long id,PipelineRequest r){ var p=get(id); apply(p,r); p.setUpdatedAt(LocalDateTime.now()); return repo.save(p); }
 // Delete child rows first (records, quality, executions), otherwise the
 // database foreign keys reject deleting a pipeline that has run before.
 @Transactional
 public void delete(Long id){
   Pipeline pipeline=get(id);
   records.deleteByPipelineId(id);
   quality.deleteByPipelineId(id);
   executions.deleteByPipelineId(id);
   repo.delete(pipeline);
 }
 public Pipeline toggle(Long id){ var p=get(id); p.setEnabled(!p.isEnabled()); return repo.save(p); }
 private void apply(Pipeline p,PipelineRequest r){
   p.setName(r.name()); p.setDescription(r.description()); p.setApiUrl(r.apiUrl());
   p.setHttpMethod(r.httpMethod()==null?"GET":r.httpMethod().toUpperCase());
   p.setHeadersJson(r.headersJson()); p.setRequestBody(r.requestBody());
   p.setEnabled(r.enabled()==null||r.enabled()); p.setScheduleIntervalMinutes(r.scheduleIntervalMinutes());
 }
}
