package ma.ensa.stageensa.agreements;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AgreementAmendmentRepository extends JpaRepository<AgreementAmendment, Long> {
    List<AgreementAmendment> findByAgreementIdOrderByVersionNo(Long agreementId);
}
