package com.blockverify.controller;

import com.blockverify.dto.AuthorizedInstituteResponse;
import com.blockverify.dto.CredentialResponse;
import com.blockverify.dto.StudentRequestResponse;
import com.blockverify.entity.CredentialType;
import com.blockverify.security.UserPrincipal;
import com.blockverify.service.StudentService;
import com.blockverify.util.FileStorageService.StoredFile;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;

/**
 * Student portal endpoints for browsing authorized institutes and submitting/tracking requests.
 */
@RestController
@RequestMapping("/api/student")
@RequiredArgsConstructor
public class StudentController {

    private final StudentService studentService;

    @GetMapping("/institutes")
    public ResponseEntity<List<AuthorizedInstituteResponse>> listAuthorizedInstitutes() {
        return ResponseEntity.ok(studentService.listAuthorizedInstitutes());
    }

    @PostMapping(value = "/requests", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<StudentRequestResponse> submitRequest(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam Long instituteId,
            @RequestParam CredentialType credentialType,
            @RequestParam(required = false) String enrollmentNo,
            @RequestParam(required = false) String degreeName,
            @RequestParam(value = "files", required = false) List<MultipartFile> files,
            @RequestParam(value = "file", required = false) MultipartFile singleFile) {

        List<MultipartFile> allFiles = new ArrayList<>();
        if (files != null) {
            allFiles.addAll(files);
        }
        if (singleFile != null) {
            allFiles.add(singleFile);
        }

        StudentRequestResponse response = studentService.submitRequest(
                principal.getId(),
                instituteId,
                credentialType,
                enrollmentNo,
                degreeName,
                allFiles
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/requests")
    public ResponseEntity<List<StudentRequestResponse>> getMyRequests(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(studentService.getMyRequests(principal.getId()));
    }

    @GetMapping("/credentials")
    public ResponseEntity<List<CredentialResponse>> getMyCredentials(
            @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(studentService.getMyCredentials(principal.getId()));
    }

    @GetMapping("/credentials/{id}/pdf")
    public ResponseEntity<Resource> downloadCredentialPdf(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return toAttachmentResponse(studentService.downloadCredentialPdf(principal.getId(), id));
    }

    @GetMapping("/credentials/{id}/qr")
    public ResponseEntity<Resource> downloadCredentialQr(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        return toAttachmentResponse(studentService.downloadCredentialQr(principal.getId(), id));
    }

    private ResponseEntity<Resource> toAttachmentResponse(StoredFile stored) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment().filename(stored.filename()).build());
        return ResponseEntity.ok()
                .headers(headers)
                .contentType(stored.mediaType())
                .body(stored.resource());
    }
}
