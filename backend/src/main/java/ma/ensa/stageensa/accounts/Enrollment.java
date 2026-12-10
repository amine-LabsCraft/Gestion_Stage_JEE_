package ma.ensa.stageensa.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Inscription annuelle : filière, niveau et indicateur de dernière année (RG4, RG16). */
@Entity
@Table(name = "enrollment")
public class Enrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "year_id", nullable = false)
    private Long yearId;

    @Column(name = "program_id", nullable = false)
    private Long programId;

    @Column(nullable = false)
    private int level;

    @Column(name = "final_year", nullable = false)
    private boolean finalYear;

    protected Enrollment() {
    }

    public Enrollment(Long studentId, Long yearId, Program program, int level) {
        this.studentId = studentId;
        this.yearId = yearId;
        this.programId = program.getId();
        this.level = level;
        this.finalYear = level == program.getYearsCount();
    }

    public Long getId() { return id; }
    public Long getStudentId() { return studentId; }
    public Long getYearId() { return yearId; }
    public Long getProgramId() { return programId; }
    public int getLevel() { return level; }
    public boolean isFinalYear() { return finalYear; }
}
