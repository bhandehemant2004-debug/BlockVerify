package com.blockverify.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Verified academic credential backed by an on-chain SHA-256 PDF hash.
 */
@Entity
@Table(
        name = "credentials",
        indexes = @Index(name = "idx_hash", columnList = "doc_hash")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Credential {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "credential_uid", nullable = false, unique = true, length = 36, columnDefinition = "CHAR(36)")
    private String credentialUid;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, unique = true)
    private DocumentRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "institute_id", nullable = false)
    private Institute institute;

    @Column(name = "student_name", nullable = false, length = 100)
    private String studentName;

    @Column(name = "degree_name", nullable = false, length = 150)
    private String degreeName;

    @Column(name = "doc_hash", nullable = false, unique = true, length = 64, columnDefinition = "CHAR(64)")
    private String docHash;

    @Column(name = "pdf_path", nullable = false, length = 500)
    private String pdfPath;

    @Column(name = "qr_path", length = 500)
    private String qrPath;

    @Column(name = "tx_hash", length = 66)
    private String txHash;

    @Column(name = "revoke_tx_hash", length = 66)
    private String revokeTxHash;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", columnDefinition = "ENUM('VALID','REVOKED')")
    private CredentialStatus status = CredentialStatus.VALID;

    @Column(name = "issued_at", updatable = false)
    private Instant issuedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @PrePersist
    void onCreate() {
        if (status == null) {
            status = CredentialStatus.VALID;
        }
        if (issuedAt == null) {
            issuedAt = Instant.now();
        }
    }
}
