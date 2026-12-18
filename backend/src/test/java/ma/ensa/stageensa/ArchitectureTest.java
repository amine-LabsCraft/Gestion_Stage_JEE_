package ma.ensa.stageensa;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static com.tngtech.archunit.library.freeze.FreezingArchRule.freeze;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Random;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

@AnalyzeClasses(packages = "ma.ensa.stageensa", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {
    @ArchTest
    static final ArchRule controleurs = freeze(noClasses().that().haveSimpleNameContaining("Controller")
            .should().dependOnClassesThat().areAssignableTo(JdbcTemplate.class)
            .orShould().dependOnClassesThat().haveSimpleNameEndingWith("Repository"));

    @ArchTest
    static final ArchRule horloge = freeze(noClasses().that().resideOutsideOfPackage("..shared.time..")
            .should().callMethod(Instant.class, "now")
            .orShould().callMethod(LocalDate.class, "now")
            .orShould().callMethod(LocalDateTime.class, "now")
            .orShould().callMethod(Clock.class, "systemDefaultZone"));

    @ArchTest
    static final ArchRule partage = freeze(noClasses().that().resideInAPackage("..shared..")
            .should().dependOnClassesThat().haveNameMatching("ma[.]ensa[.]stageensa[.](?!shared[.]).*"));

    @ArchTest
    static final ArchRule modules = freeze(slices().matching("ma.ensa.stageensa.(*)..")
            .should().beFreeOfCycles());

    @ArchTest
    static final ArchRule injection = noFields().should().beAnnotatedWith(Autowired.class);

    @ArchTest
    static final ArchRule aleatoire = noClasses().that().resideInAnyPackage("..accounts..", "..shared.security..")
            .should().dependOnClassesThat().haveFullyQualifiedName(Random.class.getName());
}
