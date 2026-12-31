package com.intelliflow.entity;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="pipelines")
public class Pipeline {

 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 // Owner: each user (incl. each one-click demo visitor) sees only own pipelines.
 // Nullable so pre-existing rows migrate safely under ddl-auto:update; ownerless
 // legacy rows are simply not visible to any user. JsonIgnore: never expose user/password hash.
 @JsonIgnore @ManyToOne @JoinColumn(name="owner_id") private User owner;
 @Column(nullable=false) private String name;
 @Column(length=1000) private String description;
 @Column(nullable=false,length=2000) private String apiUrl;
 private String sourceType="API"; // API or CSV_UPLOAD
 private String httpMethod="GET";
 @Column(length=2000) private String headersJson;
 @Column(length=2000) private String requestBody;
 private boolean enabled=true;
 private Integer scheduleIntervalMinutes;
 private LocalDateTime lastRunAt;
 private LocalDateTime createdAt=LocalDateTime.now();
 private LocalDateTime updatedAt=LocalDateTime.now();
 public Long getId(){return id;}
 public User getOwner(){return owner;} public void setOwner(User v){owner=v;}
 public String getName(){return name;} public void setName(String v){name=v;}
 public String getDescription(){return description;} public void setDescription(String v){description=v;}
 public String getApiUrl(){return apiUrl;} public void setApiUrl(String v){apiUrl=v;}
 public String getSourceType(){return sourceType;} public void setSourceType(String v){sourceType=v;}
 public String getHttpMethod(){return httpMethod;} public void setHttpMethod(String v){httpMethod=v;}
 public String getHeadersJson(){return headersJson;} public void setHeadersJson(String v){headersJson=v;}
 public String getRequestBody(){return requestBody;} public void setRequestBody(String v){requestBody=v;}
 public boolean isEnabled(){return enabled;} public void setEnabled(boolean v){enabled=v;}
 public Integer getScheduleIntervalMinutes(){return scheduleIntervalMinutes;} public void setScheduleIntervalMinutes(Integer v){scheduleIntervalMinutes=v;}
 public LocalDateTime getLastRunAt(){return lastRunAt;} public void setLastRunAt(LocalDateTime v){lastRunAt=v;}
 public LocalDateTime getCreatedAt(){return createdAt;} public LocalDateTime getUpdatedAt(){return updatedAt;} public void setUpdatedAt(LocalDateTime v){updatedAt=v;}

}
