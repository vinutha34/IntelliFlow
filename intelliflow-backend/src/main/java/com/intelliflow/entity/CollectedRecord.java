package com.intelliflow.entity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="collected_records")
public class CollectedRecord {

 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) private Pipeline pipeline;
 @ManyToOne private PipelineExecution execution;
 @Column(nullable=false,length=128) private String recordHash;
 @Column(length=10000) private String dataJson;
 private LocalDateTime collectedAt=LocalDateTime.now();
 public Long getId(){return id;}
 public Pipeline getPipeline(){return pipeline;} public void setPipeline(Pipeline v){pipeline=v;}
 public PipelineExecution getExecution(){return execution;} public void setExecution(PipelineExecution v){execution=v;}
 public String getRecordHash(){return recordHash;} public void setRecordHash(String v){recordHash=v;}
 public String getDataJson(){return dataJson;} public void setDataJson(String v){dataJson=v;}
 public LocalDateTime getCollectedAt(){return collectedAt;}

}
