package com.intelliflow;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
@SpringBootApplication @EnableScheduling
public class IntelliFlowApplication {
  public static void main(String[] args){ SpringApplication.run(IntelliFlowApplication.class,args); }
}
