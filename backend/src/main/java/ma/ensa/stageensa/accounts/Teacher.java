package ma.ensa.stageensa.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "teacher")
public class Teacher {

    @Id
    @Column(name = "account_id")
    private Long accountId;

    private String department;

    protected Teacher() {
    }

    public Teacher(Long accountId, String department) {
        this.accountId = accountId;
        this.department = department;
    }

    public Long getAccountId() { return accountId; }
    public String getDepartment() { return department; }
}
