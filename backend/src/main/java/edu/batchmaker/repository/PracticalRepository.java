package edu.batchmaker.repository;

import edu.batchmaker.domain.entity.Practical;
import edu.batchmaker.domain.enums.RecordStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PracticalRepository extends JpaRepository<Practical, Long> {

    List<Practical> findByAcademicTermIdAndStatus(Long academicTermId, RecordStatus status);

    List<Practical> findByBatchId(Long batchId);

    void deleteByBatchIdIn(List<Long> batchIds);

    boolean existsBySubjectIdAndBatchIdAndAcademicTermId(Long subjectId, Long batchId, Long termId);

    /** Full schedulable demand for a term, eagerly loaded for solver input. */
    @Query("""
            select p from Practical p
            join fetch p.subject s
            join fetch p.batch b
            where p.academicTerm.id = :termId
              and p.status = edu.batchmaker.domain.enums.RecordStatus.ACTIVE
            order by s.subjectName, b.batchName
            """)
    List<Practical> findActiveForTerm(Long termId);

    /**
     * Schedulable demand for a term, optionally narrowed to one department.
     * A null {@code departmentId} returns the whole term, so generation can be
     * scoped to a single department instead of co-scheduling every department.
     */
    @Query("""
            select p from Practical p
            join fetch p.subject s
            join fetch p.batch b
            where p.academicTerm.id = :termId
              and p.status = edu.batchmaker.domain.enums.RecordStatus.ACTIVE
              and (:departmentId is null or s.department.id = :departmentId)
            order by s.subjectName, b.batchName
            """)
    List<Practical> findActiveForTerm(Long termId, Long departmentId);
}
