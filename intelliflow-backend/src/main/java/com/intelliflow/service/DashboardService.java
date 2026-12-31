package com.intelliflow.service;
import com.intelliflow.repository.*;
import org.springframework.stereotype.Service;
import java.util.*;
@Service
public class DashboardService {
 private final PipelineRepository pipelines; private final PipelineExecutionRepository executions;
 private final CollectedRecordRepository records; private final DataQualityResultRepository quality;
 public DashboardService(PipelineRepository p,PipelineExecutionRepository e,CollectedRecordRepository r,DataQualityResultRepository q){
   pipelines=p;executions=e;records=r;quality=q; }
 public Map<String,Object> stats(){
   var recent=executions.findTop50ByOrderByStartedAtDesc();
   double avgQuality=quality.findTop50ByOrderByCreatedAtDesc().stream().mapToDouble(q->q.getQualityScore()).average().orElse(0);
   var m=new LinkedHashMap<String,Object>();
   m.put("totalRecords",records.count()); m.put("totalPipelines",pipelines.count());
   m.put("activePipelines",pipelines.countByEnabled(true)); m.put("inactivePipelines",pipelines.countByEnabled(false));
   m.put("successfulExecutions",executions.countByStatus("SUCCESS"));
   m.put("failedExecutions",executions.countByStatus("FAILED"));
   m.put("averageQualityScore",Math.round(avgQuality*10)/10.0);
   m.put("recentExecutions",recent.stream().limit(10).toList());
   return m;
 }
}
