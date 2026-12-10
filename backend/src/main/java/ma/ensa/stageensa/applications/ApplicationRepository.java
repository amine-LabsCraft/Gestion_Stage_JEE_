package ma.ensa.stageensa.applications;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ApplicationRepository extends JpaRepository<Application, Long> {

    boolean existsByStudentIdAndOfferId(Long studentId, Long offerId);

    /** RG17 : candidatures de l'étudiant dans l'année universitaire de l'offre, aux statuts donnés. */
    @Query("select count(a) from Application a where a.studentId = :student and a.yearId = :year and a.status in :statuses")
    long countByStudentYearAndStatuses(@Param("student") Long studentId, @Param("year") Long yearId,
                                       @Param("statuses") java.util.Collection<ApplicationStatus> statuses);

    @Query("""
            select count(a) from Application a where a.offerId = :offer and (a.status = ma.ensa.stageensa.applications.ApplicationStatus.CONFIRMEE
              or (a.status = ma.ensa.stageensa.applications.ApplicationStatus.ACCEPTEE and a.expiresAt > :now))""")
    long countReserved(@Param("offer") Long offerId, @Param("now") Instant now);

    @Query("select a from Application a where a.studentId = :student and a.yearId = :year and a.status = :status")
    List<Application> findByStudentYearStatus(@Param("student") Long studentId, @Param("year") Long yearId,
                                               @Param("status") ApplicationStatus status);

    @Query("""
            select a.id from Application a where a.status = ma.ensa.stageensa.applications.ApplicationStatus.ACCEPTEE
              and a.expiresAt <= :now order by a.expiresAt""")
    List<Long> findExpiredAcceptances(@Param("now") Instant now);
}
