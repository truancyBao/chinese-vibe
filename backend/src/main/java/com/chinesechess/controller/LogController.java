package com.chinesechess.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/log")
public class LogController {
    
    @PostMapping
    public ResponseEntity<Map<String, String>> receiveLogs(@RequestBody Map<String, Object> request) {
        try {
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> logs = (List<Map<String, Object>>) request.get("logs");
            
            if (logs != null) {
                for (Map<String, Object> logEntry : logs) {
                    String level = (String) logEntry.get("level");
                    String message = (String) logEntry.get("message");
                    String timestamp = (String) logEntry.get("timestamp");
                    
                    // 根据日志级别记录到相应的日志文件
                    switch (level) {
                        case "info":
                            log.info("[前端] [{}] {}", timestamp, message);
                            break;
                        case "warn":
                            log.warn("[前端] [{}] {}", timestamp, message);
                            break;
                        case "error":
                            log.error("[前端] [{}] {}", timestamp, message);
                            break;
                        case "debug":
                            log.debug("[前端] [{}] {}", timestamp, message);
                            break;
                        default:
                            log.info("[前端] [{}] {}", timestamp, message);
                    }
                }
            }
            
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            log.error("处理前端日志失败", e);
            return ResponseEntity.internalServerError().build();
        }
    }
}