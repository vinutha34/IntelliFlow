package com.intelliflow.service;
import com.intelliflow.repository.PipelineRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.LocalDateTime;
@Component
public class PipelineScheduler {
 private final PipelineRepository repo; private final ProcessingEngine engine;
 public PipelineScheduler(PipelineRepository r,ProcessingEngine e){repo=r;engine=e;}
 @Scheduled(fixedDelay=60000)
 public void runDue(){
   for(var p:repo.findByEnabledTrue()){
     if(p.getScheduleIntervalMinutes()==null||p.getScheduleIntervalMinutes()<=0) continue;
     if(p.getLastRunAt()==null||p.getLastRunAt().plusMinutes(p.getScheduleIntervalMinutes()).isBefore(LocalDateTime.now()))
       engine.run(p.getId());
   }
 }
}
