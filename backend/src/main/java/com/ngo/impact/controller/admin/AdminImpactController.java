package com.ngo.impact.controller.admin;

import com.ngo.impact.dto.ApiResponse;
import com.ngo.impact.dto.ImpactMetricDTO;
import com.ngo.impact.dto.ImpactProjectDTO;
import com.ngo.impact.service.AuditLogService;
import com.ngo.impact.service.ImpactService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/impact")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'STAFF')")
@RequiredArgsConstructor
public class AdminImpactController {

    private final ImpactService impactService;
    private final AuditLogService auditLogService;

    @GetMapping("/metrics")
    public ResponseEntity<ApiResponse<List<ImpactMetricDTO>>> listMetrics() {
        return ResponseEntity.ok(ApiResponse.success(impactService.getAllMetrics()));
    }

    @PostMapping("/metrics")
    public ResponseEntity<ApiResponse<ImpactMetricDTO>> saveMetric(@Valid @RequestBody ImpactMetricDTO request) {
        ImpactMetricDTO saved = impactService.saveMetric(request);
        auditLogService.logCurrentActor("IMPACT_METRIC_CREATED", "IMPACT_METRIC", String.valueOf(saved.getId()),
                "Saved impact metric: " + saved.getTitle());
        return ResponseEntity.ok(ApiResponse.success("Impact metric saved successfully", saved));
    }

    @PutMapping("/metrics/{id}")
    public ResponseEntity<ApiResponse<ImpactMetricDTO>> updateMetric(@PathVariable Long id, @Valid @RequestBody ImpactMetricDTO request) {
        request.setId(id);
        ImpactMetricDTO saved = impactService.saveMetric(request);
        auditLogService.logCurrentActor("IMPACT_METRIC_UPDATED", "IMPACT_METRIC", String.valueOf(saved.getId()),
                "Updated impact metric: " + saved.getTitle());
        return ResponseEntity.ok(ApiResponse.success("Impact metric updated", saved));
    }

    @DeleteMapping("/metrics/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteMetric(@PathVariable Long id) {
        impactService.deleteMetric(id);
        auditLogService.logCurrentActor("IMPACT_METRIC_DELETED", "IMPACT_METRIC", String.valueOf(id),
                "Deleted impact metric #" + id);
        return ResponseEntity.ok(ApiResponse.success("Impact metric deleted", null));
    }

    @GetMapping("/projects")
    public ResponseEntity<ApiResponse<List<ImpactProjectDTO>>> listProjects() {
        return ResponseEntity.ok(ApiResponse.success(impactService.getAllProjects()));
    }

    @PostMapping("/projects")
    public ResponseEntity<ApiResponse<ImpactProjectDTO>> saveProject(@Valid @RequestBody ImpactProjectDTO request) {
        ImpactProjectDTO saved = impactService.saveProject(request);
        auditLogService.logCurrentActor("IMPACT_PROJECT_CREATED", "IMPACT_PROJECT", String.valueOf(saved.getId()),
                "Saved impact project: " + saved.getTitle());
        return ResponseEntity.ok(ApiResponse.success("Impact project saved successfully", saved));
    }

    @PutMapping("/projects/{id}")
    public ResponseEntity<ApiResponse<ImpactProjectDTO>> updateProject(@PathVariable Long id, @Valid @RequestBody ImpactProjectDTO request) {
        request.setId(id);
        ImpactProjectDTO saved = impactService.saveProject(request);
        auditLogService.logCurrentActor("IMPACT_PROJECT_UPDATED", "IMPACT_PROJECT", String.valueOf(saved.getId()),
                "Updated impact project: " + saved.getTitle());
        return ResponseEntity.ok(ApiResponse.success("Impact project updated", saved));
    }

    @DeleteMapping("/projects/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
    public ResponseEntity<ApiResponse<Void>> deleteProject(@PathVariable Long id) {
        impactService.deleteProject(id);
        auditLogService.logCurrentActor("IMPACT_PROJECT_DELETED", "IMPACT_PROJECT", String.valueOf(id),
                "Deleted impact project #" + id);
        return ResponseEntity.ok(ApiResponse.success("Impact project deleted", null));
    }
}
