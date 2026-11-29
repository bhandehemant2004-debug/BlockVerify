package com.blockverify.controller;

import com.blockverify.dto.VerificationResponse;
import com.blockverify.service.VerifyService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Public verification endpoints allowing anyone to verify credentials by QR UID or PDF upload.
 */
@RestController
@RequestMapping("/api/verify")
@RequiredArgsConstructor
public class VerifyController {

    private final VerifyService verifyService;

    @GetMapping("/uid/{uid}")
    public ResponseEntity<VerificationResponse> verifyByUid(@PathVariable String uid) {
        return ResponseEntity.ok(verifyService.verifyByUid(uid));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<VerificationResponse> verifyByUpload(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(verifyService.verifyByUploadedPdf(file));
    }
}
