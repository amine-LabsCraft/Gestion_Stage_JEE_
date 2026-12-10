package ma.ensa.stageensa.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Compte ENTREPRISE rattaché à une organisation : responsable ou tuteur. */
@Entity
@Table(name = "company_member")
public class CompanyMember {

    @Id
    @Column(name = "account_id")
    private Long accountId;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    @Column(name = "is_manager", nullable = false)
    private boolean manager;

    @Column(name = "job_title")
    private String jobTitle;

    protected CompanyMember() {
    }

    public CompanyMember(Long accountId, Long companyId, boolean manager, String jobTitle) {
        this.accountId = accountId;
        this.companyId = companyId;
        this.manager = manager;
        this.jobTitle = jobTitle;
    }

    public Long getAccountId() { return accountId; }
    public Long getCompanyId() { return companyId; }
    public boolean isManager() { return manager; }
    public String getJobTitle() { return jobTitle; }
}
