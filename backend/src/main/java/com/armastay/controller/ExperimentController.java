package com.armastay.controller;

import com.armastay.ai.experiment.AiExperiment;
import com.armastay.ai.experiment.ExperimentMode;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Research endpoints for the thesis experiment. They answer 404 unless the application was started
 * with ai.experiment.mode other than "off", and they are limited to ADMIN.
 */
@RestController
@RequestMapping("/experiment")
public class ExperimentController {

    private final AiExperiment experiment;

    public ExperimentController(AiExperiment experiment) {
        this.experiment = experiment;
    }

    @GetMapping("/mode")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Map<String, Object>> mode() {
        if (!experiment.switchAllowed()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(Map.of("mode", experiment.mode().name()));
    }

    @PutMapping("/mode")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Map<String, Object>> setMode(@RequestBody Map<String, String> body) {
        ExperimentMode requested = ExperimentMode.parse(body == null ? null : body.get("mode"));
        if (!experiment.setMode(requested)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(Map.of("mode", experiment.mode().name()));
    }

    @GetMapping("/trace/{conversationId}")
    @PreAuthorize("hasAuthority('ADMIN')")
    public ResponseEntity<Map<String, Object>> trace(@PathVariable Long conversationId) {
        if (!experiment.switchAllowed()) {
            return ResponseEntity.notFound().build();
        }
        Map<String, Object> turn = experiment.lastTurn(conversationId);
        return turn == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(new LinkedHashMap<>(turn));
    }
}
