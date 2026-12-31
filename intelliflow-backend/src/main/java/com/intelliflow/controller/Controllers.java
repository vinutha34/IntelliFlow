package com.intelliflow.controller;
import com.intelliflow.dto.Dtos.*;
import com.intelliflow.repository.*;
import com.intelliflow.service.*;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import java.nio.charset.StandardCharsets;
import java.util.*;
@RestController @RequestMapping("/api")
class HealthController{ @GetMapping("/health") Map<String,Object> health(){return Map.of("status","UP","app","IntelliFlow");} }
@RestController @RequestMapping("/api/auth")
class AuthController{
 private final AuthService s; private final DemoService demo;
 AuthController(AuthService s,DemoService demo){this.s=s;this.demo=demo;}
 @PostMapping("/register") Object register(@Valid @RequestBody AuthRequest r){return s.register(r);}
 @PostMapping("/login") Object login(@Valid @RequestBody AuthRequest r){return s.login(r);}
 @PostMapping("/demo") Object demo(){return demo.demoLogin();}
}
@RestController @RequestMapping("/api/pipelines")
class PipelineController{
 private final PipelineService s; private final ProcessingEngine engine; private final CurrentUser currentUser;
 PipelineController(PipelineService s,ProcessingEngine e,CurrentUser currentUser){this.s=s;engine=e;this.currentUser=currentUser;}
 @GetMapping Object list(){return s.list();}
 @GetMapping("/{id}") Object get(@PathVariable Long id){return s.get(id);}
 @PostMapping Object create(@Valid @RequestBody PipelineRequest r){return s.create(r);}
 @PutMapping("/{id}") Object update(@PathVariable Long id,@Valid @RequestBody PipelineRequest r){return s.update(id,r);}
 @DeleteMapping("/{id}") Object delete(@PathVariable Long id){s.delete(id);return Map.of("deleted",id);}
 @PostMapping("/{id}/toggle") Object toggle(@PathVariable Long id){return s.toggle(id);}
 @PostMapping("/{id}/run") Object run(@PathVariable Long id){return engine.runOwned(id,currentUser.id());}
 // JWT-protected like every /api/pipelines route (SecurityConfig).
 @PostMapping(value="/upload-csv",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
 Object uploadCsv(@RequestParam("file") MultipartFile file,
                  @RequestParam(value="name",required=false) String name) throws Exception{
   if(file==null||file.isEmpty()) throw new IllegalArgumentException("CSV file is empty");
   String csv=new String(file.getBytes(),StandardCharsets.UTF_8);
   return engine.uploadCsv(name,file.getOriginalFilename(),csv,currentUser.require()); }
}
@RestController @RequestMapping("/api")
class DashboardController{
 private final DashboardService d; private final PipelineExecutionRepository executions;
 private final DataQualityResultRepository quality; private final CollectedRecordRepository records;
 private final CurrentUser currentUser;
 DashboardController(DashboardService d,PipelineExecutionRepository e,DataQualityResultRepository q,CollectedRecordRepository r,CurrentUser currentUser){
   this.d=d;executions=e;quality=q;records=r;this.currentUser=currentUser;}
 @GetMapping("/dashboard") Object dashboard(){return d.stats();}
 @GetMapping("/executions") Object executions(){return executions.findTop50ByPipelineOwnerIdOrderByStartedAtDesc(currentUser.id());}
 @GetMapping("/quality") Object quality(){return quality.findTop50ByPipelineOwnerIdOrderByCreatedAtDesc(currentUser.id());}
 @GetMapping("/records") Object records(){return records.findByPipelineOwnerIdOrderByCollectedAtDesc(currentUser.id());}
 @GetMapping(value="/reports/executions.csv",produces="text/csv")
 ResponseEntity<String> csv(){
   var sb=new StringBuilder("id,pipeline,status,startedAt,durationMs,fetched,inserted,skipped,failed,error\n");
   executions.findByPipelineOwnerIdOrderByStartedAtDesc(currentUser.id()).forEach(e->sb.append(e.getId()).append(',').append(e.getPipeline().getName()).append(',')
     .append(e.getStatus()).append(',').append(e.getStartedAt()).append(',').append(e.getDurationMs()).append(',')
     .append(e.getRecordsFetched()).append(',').append(e.getRecordsInserted()).append(',')
     .append(e.getRecordsSkipped()).append(',').append(e.getRecordsFailed()).append(',')
     .append(e.getErrorMessage()==null?"":e.getErrorMessage().replace(",",";")).append("\n"));
   return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=executions.csv").body(sb.toString());
 }
}
@RestController @RequestMapping("/api/ai")
class AiController{
 private final AiService ai; private final PipelineService pipelines;
 AiController(AiService ai,PipelineService p){this.ai=ai;pipelines=p;}
 @PostMapping("/chat") Object chat(@Valid @RequestBody AiChatRequest r){return ai.chat(r);}
 @GetMapping("/conversations/{id}") Object history(@PathVariable Long id){return ai.history(id);}
 // Pipeline creation from AI happens ONLY after explicit user approval here.
 @PostMapping("/approve-pipeline") Object approve(@Valid @RequestBody ApprovePipelineRequest r){
   return pipelines.create(new PipelineRequest(r.name(),r.description(),r.apiUrl(),r.httpMethod(),null,null,true,r.scheduleIntervalMinutes())); }
}
