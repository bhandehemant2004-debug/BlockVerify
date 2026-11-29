package com.blockverify.repository;

import com.blockverify.entity.Credential;
import com.blockverify.entity.CredentialStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for issued {@link Credential} records.
 */
public interface CredentialRepository extends JpaRepository<Credential, Long> {

    Optional<Credential> findByCredentialUid(String credentialUid);

    Optional<Credential> findByDocHash(String docHash);

    List<Credential> findByStudentIdOrderByIssuedAtDesc(Long studentId);

    List<Credential> findByInstituteIdOrderByIssuedAtDesc(Long instituteId);

    Optional<Credential> findByIdAndInstituteId(Long id, Long instituteId);

    long countByStatus(CredentialStatus status);
}
