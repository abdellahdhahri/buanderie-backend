
package tn.softsys.buanderie.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/test")
public class TestController {

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "message", "Le backend Buanderie fonctionne correctement",
                "timestamp", Instant.now().toString()
        ));
    }
    @GetMapping("/health2")
    public ResponseEntity<Map<String, Object>> healthTest2() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "message", "Le backend Buanderie fonctionne correctement",
                "timestamp", Instant.now().toString()
        ));
    }

    @GetMapping("/health3")
    public ResponseEntity<Map<String, Object>> healthTest3() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "message", "Le backend Buanderie fonctionne correctement",
                "timestamp", Instant.now().toString()
        ));
    }
    @GetMapping("/health4")
    public ResponseEntity<Map<String, Object>> healthTest4() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "message", "Le backend Buanderie fonctionne correctement",
                "timestamp", Instant.now().toString()
        ));
    }
    @GetMapping("/health5")
    public ResponseEntity<Map<String, Object>> healthTest5() {
        return ResponseEntity.ok(Map.of(
                "status", "UP",
                "message", "Le backend Buanderie fonctionne correctement",
                "timestamp", Instant.now().toString()
        ));
    }
}
