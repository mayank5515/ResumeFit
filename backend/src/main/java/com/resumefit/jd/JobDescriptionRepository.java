package com.resumefit.jd;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface JobDescriptionRepository extends JpaRepository<JobDescription, Long> {

    Optional<JobDescription> findByIdAndUserId(Long id, Long userId);

    List<JobDescription> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    List<JobDescription> findAllByIdInAndUserId(Collection<Long> ids, Long userId);

    long countByUserId(Long userId);
}
