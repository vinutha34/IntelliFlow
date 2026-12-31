package com.intelliflow.service;
import com.fasterxml.jackson.databind.*;
import com.intelliflow.dto.Dtos.*;
import com.intelliflow.entity.*;
import com.intelliflow.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import java.util.*; import java.util.regex.*;
/** AI Data Engineer. Gemini is called only from the backend (key from env).
 *  Without a key, a rule-based fallback still answers status/count/failure
 *  questions from real DB data and proposes pipelines for user approval.
 *  Gemini never runs SQL/code; operations go through backend services. */
@Service
public class AiService {
 private final AiConversationRepository conversations; private final AiMessageRepository messages;
 private final PipelineRepository pipelines; private final PipelineExecutionRepository executions;
 private final CollectedRecordRepository records; private final ProcessingEngine engine;
 private final ObjectMapper mapper=new ObjectMapper(); private final RestTemplate http;
 @Value("${app.gemini-api-key:}") private String apiKey;
 @Value("${app.gemini-model:gemini-3.5-flash-lite}") private String model;
 private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(AiService.class);
 public AiService(AiConversationRepository c,AiMessageRepository m,PipelineRepository p,
   PipelineExecutionRepository e,CollectedRecordRepository r,ProcessingEngine eng,RestTemplate http){
   conversations=c;messages=m;pipelines=p;executions=e;records=r;engine=eng;this.http=http; }
 public Map<String,Object> chat(AiChatRequest req){
   var conv=req.conversationId()==null?conversations.save(new AiConversation())
     :conversations.findById(req.conversationId()).orElseGet(()->conversations.save(new AiConversation()));
   save(conv,"user",req.message());
   var result=handle(req.message());
   save(conv,"assistant",String.valueOf(result.get("reply")));
   result.put("conversationId",conv.getId()); return result;
 }
 private Map<String,Object> handle(String msg){
   String low=msg.toLowerCase();
   var urlMatcher=Pattern.compile("https?://\\S+").matcher(msg);
   if(low.contains("create")&&urlMatcher.find()){
     String url=urlMatcher.group().replaceAll("[.,)]$","");
     Integer mins=low.contains("every day")||low.contains("daily")?1440:low.contains("hour")?60:null;
     var proposal=new LinkedHashMap<String,Object>();
     proposal.put("name","Pipeline from AI"); proposal.put("description","Created via AI assistant: "+msg);
     proposal.put("apiUrl",url); proposal.put("httpMethod","GET"); proposal.put("scheduleIntervalMinutes",mins);
     return reply("I prepared this pipeline proposal. Review it and click Approve to create it — nothing runs until you approve.",proposal);
   }
   if(low.startsWith("run ")){
     for(var p:pipelines.findAll()) if(low.contains(p.getName().toLowerCase())){
       var e=engine.run(p.getId());
       return reply("Ran pipeline '"+p.getName()+"': "+e.getStatus()+", fetched "+e.getRecordsFetched()
         +", inserted "+e.getRecordsInserted()+", skipped "+e.getRecordsSkipped()+".",null);
     }
     return reply("I could not find a pipeline with that name. Existing: "+names(),null);
   }
   if(low.contains("fail")||low.contains("why")){
     var failed=executions.findTop50ByOrderByStartedAtDesc().stream().filter(e->"FAILED".equals(e.getStatus())).findFirst();
     if(failed.isPresent()){var e=failed.get();
       return reply("Latest failure: pipeline '"+e.getPipeline().getName()+"' at "+e.getStartedAt()
         +". Error: "+e.getErrorMessage()+". Suggestion (AI-generated): check the API URL, headers/auth, and whether the source is reachable, then run again.",null);}
     return reply("No failed executions found in the database.",null);
   }
   if(low.contains("how many")||low.contains("status")||low.contains("records")||low.contains("pipeline")){
     return reply("Verified from database: "+pipelines.count()+" pipelines ("+pipelines.countByEnabled(true)
       +" active), "+records.count()+" records collected, "+executions.countByStatus("SUCCESS")
       +" successful and "+executions.countByStatus("FAILED")+" failed executions.",null);
   }
   String gemini=askGemini(msg);
   if(gemini!=null) return reply(gemini,null);
   return reply("I can help with: 'Create a pipeline using https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson every day', "
     +"'Run <pipeline name>', 'Show status of all pipelines', 'How many records were collected?', "
     +"'Explain why my pipeline failed'. Set GEMINI_API_KEY on the backend for open-ended answers.",null);
 }
 private String askGemini(String msg){
   if(apiKey==null||apiKey.isBlank()) return null;
   try{
     String context="You are IntelliFlow's AI Data Engineer. Verified DB facts: pipelines="+pipelines.count()
       +", active="+pipelines.countByEnabled(true)+", records="+records.count()
       +", success="+executions.countByStatus("SUCCESS")+", failed="+executions.countByStatus("FAILED")
       +". Answer using only these facts for numbers. User: "+msg;
     var body=Map.of("contents",List.of(Map.of("parts",List.of(Map.of("text",context)))));
     var headers=new HttpHeaders(); headers.setContentType(MediaType.APPLICATION_JSON); headers.set("x-goog-api-key",apiKey);
     String url="https://generativelanguage.googleapis.com/v1beta/models/"+model+":generateContent";
     String resp=http.exchange(url,HttpMethod.POST,new HttpEntity<>(body,headers),String.class).getBody();
     if(resp==null||resp.isBlank()) return null;
     JsonNode n=mapper.readTree(resp);
     // Join every text part (Gemini may split one answer across parts).
     var sb=new StringBuilder();
     for(JsonNode part:n.path("candidates").path(0).path("content").path("parts"))
       if(part.hasNonNull("text")) sb.append(part.get("text").asText());
     String text=sb.toString().trim();
     if(text.isEmpty()){
       // e.g. prompt blocked by safety filters: promptFeedback.blockReason
       log.warn("Gemini returned no text (blockReason={})",
         n.path("promptFeedback").path("blockReason").asText("none"));
       return null;
     }
     return text;
   }catch(Exception e){
     // Graceful fallback; log only the error type, never the API key.
     log.warn("Gemini call failed ({}), using rule-based fallback",e.getClass().getSimpleName());
     return null;
   }
 }
 private String names(){ return pipelines.findAll().stream().map(Pipeline::getName).toList().toString(); }
 private Map<String,Object> reply(String text,Object proposal){
   var m=new LinkedHashMap<String,Object>(); m.put("reply",text); if(proposal!=null)m.put("proposal",proposal); return m; }
 private void save(AiConversation c,String role,String content){
   var m=new AiMessage(); m.setConversation(c); m.setRole(role); m.setContent(content); messages.save(m); }
 public List<AiMessage> history(Long id){ return messages.findByConversationIdOrderByCreatedAtAsc(id); }
}
