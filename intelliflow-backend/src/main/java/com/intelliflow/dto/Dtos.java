package com.intelliflow.dto;
import jakarta.validation.constraints.*;
public class Dtos {
 public record AuthRequest(String name,@Email @NotBlank String email,@NotBlank String password){}
 public record PipelineRequest(@NotBlank String name,String description,@NotBlank String apiUrl,
   String httpMethod,String headersJson,String requestBody,Boolean enabled,Integer scheduleIntervalMinutes){}
 public record AiChatRequest(Long conversationId,@NotBlank String message){}
 public record ApprovePipelineRequest(@NotBlank String name,String description,@NotBlank String apiUrl,
   String httpMethod,Integer scheduleIntervalMinutes){}
}
