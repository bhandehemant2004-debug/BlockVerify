package com.blockverify.controller;

import com.blockverify.dto.CredentialResponse;
import com.blockverify.dto.InstituteRequestResponse;
import com.blockverify.dto.RejectRequest;
import com.blockverify.entity.RequestStatus;
import com.blockverify.security.UserPrincipal;
import com.blockverify.service.InstituteService;
import com.blockverify.util.FileStorageService.StoredFile;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Institute portal endpoints for reviewing student verification requests and managing issued credentials.
 */
@RestController
@RequestMapping("/api/institute")
@RequiredArgsConstructor
public class InstituteController {

    private final InstituteService instituteService;

    @GetMapping("/requests")
    public ResponseEntity<List<InstituteRequestResponse>> listRequests(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "PENDING") RequestStatus status) {
        return ResponseEntity.ok(instituteService.listRequests(principal.getId(), status));
    }

    @GetMapping("/requests/{id}/documents")
    public ResponseEntity<Resource> downloadDocument(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int index) {
        StoredFile stored = instituteService.downloadRequestDocument(principal.getId(), id, index);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment().filename(stored.filename()).build());
        return ResponseEntity.ok()
                .headers(headers)
                .contentType(stored.mediaType())
                .body(stored.resource());
    }

    @PostMapping("/requests/{id}/approve")
    public ResponseEntity<CredentialResponse> approveRequest(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return ResponseEntity.ok(instituteService.approveRequest(principal.getId(), id));
    }

    @PostMapping("/requests/{id}/reject")
    public ResponseEntity<InstituteRequestResponse> rejectRequest(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody RejectRequest rejectRequest) {
        return ResponseEntity.ok(instituteService.rejectRequest(principal.getId(), id, rejectRequest));
    }

    @GetMapping("/credentials")
    public ResponseEntity<List<CredentialResponse>> listCredentials(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(instituteService.listCredentials(principal.getId()));
    }

    @PostMapping("/credentials/{id}/revoke")
    public ResponseEntity<CredentialResponse> revokeCredential(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return ResponseEntity.ok(instituteService.revokeCredential(principal.getId(), id));
    }
}
