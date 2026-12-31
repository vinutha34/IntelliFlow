package com.intelliflow.entity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="data_quality_results")
public class DataQualityResult {

 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) private Pipeline pipeline;
 @ManyToOne(optional=false) private PipelineExecution execution;
 private int totalChecked, validRecords, invalidRecords, duplicateRecords, missingValues;
 private double qualityScore;
 @Column(length=2000) private String suggestions;
 private LocalDateTime createdAt=LocalDateTime.now();
 public Long getId(){return id;}
 public Pipeline getPipeline(){return pipeline;} public void setPipeline(Pipeline v){pipeline=v;}
 public PipelineExecution getExecution(){return execution;} public void setExecution(PipelineExecution v){execution=v;}
 public int getTotalChecked(){return totalChecked;} public void setTotalChecked(int v){totalChecked=v;}
 public int getValidRecords(){return validRecords;} public void setValidRecords(int v){validRecords=v;}
 public int getInvalidRecords(){return invalidRecords;} public void setInvalidRecords(int v){invalidRecords=v;}
 public int getDuplicateRecords(){return duplicateRecords;} public void setDuplicateRecords(int v){duplicateRecords=v;}
 public int getMissingValues(){return missingValues;} public void setMissingValues(int v){missingValues=v;}
 public double getQualityScore(){return qualityScore;} public void setQualityScore(double v){qualityScore=v;}
 public String getSuggestions(){return suggestions;} public void setSuggestions(String v){suggestions=v;}
 public LocalDateTime getCreatedAt(){return createdAt;}

}
