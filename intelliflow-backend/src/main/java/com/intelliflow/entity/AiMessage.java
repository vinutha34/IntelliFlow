package com.intelliflow.entity;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="ai_messages")
public class AiMessage {

 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(optional=false) private AiConversation conversation;
 private String role; // user or assistant
 @Column(length=10000) private String content;
 private LocalDateTime createdAt=LocalDateTime.now();
 public Long getId(){return id;}
 public AiConversation getConversation(){return conversation;} public void setConversation(AiConversation v){conversation=v;}
 public String getRole(){return role;} public void setRole(String v){role=v;}
 public String getContent(){return content;} public void setContent(String v){content=v;}
 public LocalDateTime getCreatedAt(){return createdAt;}

}
