package com.blockverify.repository;

import com.blockverify.entity.DocumentRequest;
import com.blockverify.entity.RequestStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for {@link DocumentRequest} submissions.
 */
public interface DocumentRequestRepository extends JpaRepository<DocumentRequest, Long> {

    List<DocumentRequest> findByInstituteIdAndStatusOrderByCreatedAtDesc(Long instituteId, RequestStatus status);

    /**
     * Convenience lookup for pending requests assigned to a specific institute.
     */
    default List<DocumentRequest> findPendingByInstituteId(Long instituteId) {
        return findByInstituteIdAndStatusOrderByCreatedAtDesc(instituteId, RequestStatus.PENDING);
    }

    List<DocumentRequest> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    Optional<DocumentRequest> findByIdAndInstituteId(Long id, Long instituteId);

    boolean existsByInstituteId(Long instituteId);
}
