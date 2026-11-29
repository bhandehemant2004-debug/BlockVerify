package com.blockverify.controller;

import com.blockverify.dto.AdminStatsResponse;
import com.blockverify.dto.CreateInstituteRequest;
import com.blockverify.dto.InstituteResponse;
import com.blockverify.dto.RemoveInstituteResponse;
import com.blockverify.service.AdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Admin-only endpoints for institute lifecycle, on-chain authorization, and platform stats.
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final AdminService adminService;

    @PostMapping("/institutes")
    public ResponseEntity<InstituteResponse> createInstitute(@Valid @RequestBody CreateInstituteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminService.createInstitute(request));
    }

    @GetMapping("/institutes")
    public ResponseEntity<List<InstituteResponse>> listInstitutes() {
        return ResponseEntity.ok(adminService.listInstitutes());
    }

    @PostMapping("/institutes/{id}/authorize")
    public ResponseEntity<InstituteResponse> authorizeInstitute(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.authorizeInstitute(id));
    }

    @DeleteMapping("/institutes/{id}")
    public ResponseEntity<RemoveInstituteResponse> removeInstitute(@PathVariable Long id) {
        return ResponseEntity.ok(adminService.removeInstitute(id));
    }

    @GetMapping("/stats")
    public ResponseEntity<AdminStatsResponse> getStats() {
        return ResponseEntity.ok(adminService.getStats());
    }
}
