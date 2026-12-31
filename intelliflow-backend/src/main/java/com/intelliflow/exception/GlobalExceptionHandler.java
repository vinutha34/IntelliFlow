package com.intelliflow.exception;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestControllerAdvice
public class GlobalExceptionHandler {
 @ExceptionHandler(IllegalArgumentException.class)
 ResponseEntity<?> bad(IllegalArgumentException e){ return ResponseEntity.badRequest().body(Map.of("error",e.getMessage())); }
 @ExceptionHandler(Exception.class)
 ResponseEntity<?> err(Exception e){ return ResponseEntity.status(500).body(Map.of("error",String.valueOf(e.getMessage()))); }
}
