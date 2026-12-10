package ma.ensa.stageensa.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Profil étudiant (composition du compte), matricule unique (RG4). */
@Entity
@Table(name = "student")
public class Student {

    @Id
    @Column(name = "account_id")
    private Long accountId;

    @Column(name = "student_number", nullable = false)
    private String studentNumber;

    private String phone;
    private String skills;
    private String links;

    @Column(name = "cv_document_id")
    private Long cvDocumentId;

    protected Student() {
    }

    public Student(Long accountId, String studentNumber) {
        this.accountId = accountId;
        this.studentNumber = studentNumber;
    }

    public void updateProfile(String phone, String skills, String links) {
        this.phone = phone;
        this.skills = skills;
        this.links = links;
    }

    public void attachCv(Long documentId) {
        this.cvDocumentId = documentId;
    }

    public Long getAccountId() { return accountId; }
    public String getStudentNumber() { return studentNumber; }
    public String getPhone() { return phone; }
    public String getSkills() { return skills; }
    public String getLinks() { return links; }
    public Long getCvDocumentId() { return cvDocumentId; }
}
