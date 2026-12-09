package com.resumefit.analysis;

import com.resumefit.analysis.AnalysisDtos.AnalysisSummary;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface AnalysisRepository extends JpaRepository<Analysis, Long> {

    Optional<Analysis> findByIdAndUserId(Long id, Long userId);

    List<Analysis> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserId(Long userId);

    @Query("select avg(a.score) from Analysis a where a.userId = :userId")
    Double averageScore(@Param("userId") Long userId);

    /** List view in one query: joins the resume file name and the JD company/role. */
    @Query("""
            select new com.resumefit.analysis.AnalysisDtos$AnalysisSummary(
                a.id, r.id, r.fileName, j.id, j.company, j.role, a.score, a.createdAt)
            from Analysis a, com.resumefit.resume.Resume r, com.resumefit.jd.JobDescription j
            where a.userId = :userId and r.id = a.resumeId and j.id = a.jdId
            order by a.createdAt desc
            """)
    List<AnalysisSummary> findSummaries(@Param("userId") Long userId);
}
