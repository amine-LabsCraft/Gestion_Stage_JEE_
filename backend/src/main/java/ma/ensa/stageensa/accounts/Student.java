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

    private String skills;
    private String links;

    /** Code attribué par l'université, unique lorsqu'il est renseigné. */
    @Column(name = "apogee_code")
    private String apogeeCode;

    @Column(name = "cv_document_id")
    private Long cvDocumentId;

    protected Student() {
    }

    public Student(Long accountId, String studentNumber) {
        this.accountId = accountId;
        this.studentNumber = studentNumber;
    }

    public void updateProfile(String skills, String links, String apogeeCode) {
        this.skills = skills;
        this.links = links;
        this.apogeeCode = apogeeCode;
    }

    public void attachCv(Long documentId) {
        this.cvDocumentId = documentId;
    }

    public Long getAccountId() { return accountId; }
    public String getStudentNumber() { return studentNumber; }
    public String getSkills() { return skills; }
    public String getLinks() { return links; }
    public String getApogeeCode() { return apogeeCode; }
    public Long getCvDocumentId() { return cvDocumentId; }
}
