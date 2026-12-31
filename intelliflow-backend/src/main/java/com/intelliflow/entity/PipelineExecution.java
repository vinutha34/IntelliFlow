package com.intelliflow.entity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="pipeline_executions")
public class PipelineExecution {

 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) private Pipeline pipeline;
 private String status; // RUNNING, SUCCESS, FAILED
 private LocalDateTime startedAt=LocalDateTime.now();
 private LocalDateTime finishedAt;
 private long durationMs;
 private int recordsFetched, recordsInserted, recordsUpdated, recordsSkipped, recordsFailed;
 @Column(length=2000) private String errorMessage;
 public Long getId(){return id;}
 public Pipeline getPipeline(){return pipeline;} public void setPipeline(Pipeline v){pipeline=v;}
 public String getStatus(){return status;} public void setStatus(String v){status=v;}
 public LocalDateTime getStartedAt(){return startedAt;} public LocalDateTime getFinishedAt(){return finishedAt;} public void setFinishedAt(LocalDateTime v){finishedAt=v;}
 public long getDurationMs(){return durationMs;} public void setDurationMs(long v){durationMs=v;}
 public int getRecordsFetched(){return recordsFetched;} public void setRecordsFetched(int v){recordsFetched=v;}
 public int getRecordsInserted(){return recordsInserted;} public void setRecordsInserted(int v){recordsInserted=v;}
 public int getRecordsUpdated(){return recordsUpdated;} public void setRecordsUpdated(int v){recordsUpdated=v;}
 public int getRecordsSkipped(){return recordsSkipped;} public void setRecordsSkipped(int v){recordsSkipped=v;}
 public int getRecordsFailed(){return recordsFailed;} public void setRecordsFailed(int v){recordsFailed=v;}
 public String getErrorMessage(){return errorMessage;} public void setErrorMessage(String v){errorMessage=v;}

}
