package ma.ensa.stageensa.accounts;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Filière ; la dernière année d'étude correspond à years_count (RG16). */
@Entity
@Table(name = "program")
public class Program {

    @Id
    private Long id;

    @Column(nullable = false)
    private String code;

    @Column(nullable = false)
    private String label;

    @Column(name = "years_count", nullable = false)
    private int yearsCount;

    protected Program() {
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLabel() { return label; }
    public int getYearsCount() { return yearsCount; }
}
