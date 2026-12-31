package com.intelliflow.entity;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="ai_conversations")
public class AiConversation {

 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @JsonIgnore @ManyToOne @JoinColumn(name="owner_id") private User owner;
 private String title="AI Chat";
 private LocalDateTime createdAt=LocalDateTime.now();
 public Long getId(){return id;}
 public User getOwner(){return owner;} public void setOwner(User v){owner=v;} public String getTitle(){return title;} public void setTitle(String v){title=v;}
 public LocalDateTime getCreatedAt(){return createdAt;}

}
