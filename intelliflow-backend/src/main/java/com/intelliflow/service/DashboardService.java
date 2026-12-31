package com.intelliflow.service;
import com.intelliflow.repository.*;
import org.springframework.stereotype.Service;
import java.util.*;
@Service
public class DashboardService {
 private final PipelineRepository pipelines; private final PipelineExecutionRepository executions;
 private final CollectedRecordRepository records; private final DataQualityResultRepository quality;
 private final CurrentUser currentUser;
 public DashboardService(PipelineRepository p,PipelineExecutionRepository e,CollectedRecordRepository r,DataQualityResultRepository q,CurrentUser currentUser){
   pipelines=p;executions=e;records=r;quality=q;this.currentUser=currentUser; }
 public Map<String,Object> stats(){
   Long ownerId=currentUser.id();
   var recent=executions.findTop50ByPipelineOwnerIdOrderByStartedAtDesc(ownerId);
   double avgQuality=quality.findTop50ByPipelineOwnerIdOrderByCreatedAtDesc(ownerId).stream().mapToDouble(q->q.getQualityScore()).average().orElse(0);
   var m=new LinkedHashMap<String,Object>();
   m.put("totalRecords",records.countByPipelineOwnerId(ownerId)); m.put("totalPipelines",pipelines.countByOwnerId(ownerId));
   m.put("activePipelines",pipelines.countByOwnerIdAndEnabled(ownerId,true)); m.put("inactivePipelines",pipelines.countByOwnerIdAndEnabled(ownerId,false));
   m.put("successfulExecutions",executions.countByPipelineOwnerIdAndStatus(ownerId,"SUCCESS"));
   m.put("failedExecutions",executions.countByPipelineOwnerIdAndStatus(ownerId,"FAILED"));
   m.put("averageQualityScore",Math.round(avgQuality*10)/10.0);
   m.put("recentExecutions",recent.stream().limit(10).toList());
   return m;
 }
}
