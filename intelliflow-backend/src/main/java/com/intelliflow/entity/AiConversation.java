package com.intelliflow.entity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="ai_conversations")
public class AiConversation {

 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 private String title="AI Chat";
 private LocalDateTime createdAt=LocalDateTime.now();
 public Long getId(){return id;} public String getTitle(){return title;} public void setTitle(String v){title=v;}
 public LocalDateTime getCreatedAt(){return createdAt;}

}
