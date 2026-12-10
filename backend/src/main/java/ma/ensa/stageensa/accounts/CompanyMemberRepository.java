package ma.ensa.stageensa.accounts;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompanyMemberRepository extends JpaRepository<CompanyMember, Long> {
    List<CompanyMember> findByCompanyId(Long companyId);
}
