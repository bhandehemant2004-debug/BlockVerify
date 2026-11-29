package com.blockverify.repository;

import com.blockverify.entity.Institute;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for {@link Institute} profiles.
 */
public interface InstituteRepository extends JpaRepository<Institute, Long> {

    Optional<Institute> findByUserId(Long userId);

    Optional<Institute> findByCode(String code);

    boolean existsByCode(String code);

    boolean existsByWalletAddress(String walletAddress);

    List<Institute> findByAuthorizedTrue();

    List<Institute> findByAuthorizedTrueAndUserEnabledTrueOrderByNameAsc();

    List<Institute> findAllByOrderByCreatedAtDesc();

    long countByAuthorizedTrue();
}
