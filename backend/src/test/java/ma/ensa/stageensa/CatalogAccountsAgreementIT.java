package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.agreements.AgreementService;
import ma.ensa.stageensa.applications.ApplicationQueries;
import ma.ensa.stageensa.offers.OfferDtos;
import ma.ensa.stageensa.offers.OfferQueries;
import ma.ensa.stageensa.offers.OfferType;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.files.DocumentService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Catalogue (F2.4, RG11), comptes (RG1, RG2, RG4, RG5), offres publiées (RG12, RG14), convention (RG25, RG29, RG30). */
class CatalogAccountsAgreementIT extends IntegrationTest {

    @Autowired OfferQueries offerQueries;
    @Autowired ApplicationQueries applicationQueries;
    @Autowired DocumentService documents;
    @Autowired AuditService audit;

    @Test
    void catalogueFiltreParFiliereEtatEtCriteres() {
        Actor casa = company("Casablanca", "Banque");
        Actor rabat = company("Rabat", "Industrie");
        long pfeCasa = pfeOffer(casa, 2);
        long pfeRabat = pfeOffer(rabat, 1);
        long ge = publishedOffer(casa, OfferType.PFE, 1, LocalDate.of(2027, 2, 1), 4, LocalDate.of(2026, 12, 15), "GE");
        long draft = offers.create(casa, new OfferDtos.OfferInput("Brouillon", "x", null, OfferType.PFE, 4,
                LocalDate.of(2027, 2, 1), LocalDate.of(2026, 12, 15), "Casablanca", "x", 1, java.util.List.of(programId("IID")),
                java.util.List.of()));
        Actor student = student("IID", 5);

        var all = offerQueries.catalog(student, null, null, null, null, null, 0, 20);
        assertThat(all.items()).extracting(c -> c.id()).contains(pfeCasa, pfeRabat).doesNotContain(ge, draft);
        assertThat(offerQueries.catalog(student, null, null, "Khouribga", null, null, 0, 20).items())
                .extracting(c -> c.id()).containsExactlyInAnyOrder(pfeCasa, pfeRabat);
        assertThat(offerQueries.catalog(student, null, null, "Rabat", null, null, 0, 20).items()).isEmpty();
        assertThat(offerQueries.catalog(student, null, null, null, companyOf(casa.id()), null, 0, 20).items())
                .extracting(c -> c.id()).containsExactly(pfeCasa);
        assertThat(offerQueries.catalog(student, null, "STAGE_ETE", null, null, null, 0, 20).items()).isEmpty();
        assertThat(offerQueries.catalog(student, null, null, null, null, "Java", 0, 1).total()).isEqualTo(2);
        assertThat(offerQueries.catalog(student, null, null, null, null, "Java", 0, 1).items()).hasSize(1);
        // RG11 : invisible une fois la date limite dépassée.
        setToday(LocalDate.of(2026, 12, 16));
        assertThat(offerQueries.catalog(student, null, null, null, null, null, 0, 20).items()).isEmpty();
    }

    @Test
    void offrePublieeModificationLimiteeEtSuppression() {
        Actor manager = company("Fès", "Textile");
        long offer = pfeOffer(manager, 2);
        // RG12 : seuls complément et date limite (toujours avant le début) restent modifiables.
        offers.updatePublished(manager, offer, new OfferDtos.PublishedUpdate("Précisions fictives", LocalDate.of(2026, 12, 20)));
        assertThat(jdbc.queryForObject("SELECT deadline FROM offer WHERE id = ?", java.sql.Date.class, offer).toLocalDate())
                .isEqualTo(LocalDate.of(2026, 12, 20));
        assertThatThrownBy(() -> offers.update(manager, offer, new OfferDtos.OfferInput("Autre", "x", null, OfferType.PFE, 5,
                LocalDate.of(2027, 2, 1), LocalDate.of(2026, 12, 15), "Fès", "x", 1, java.util.List.of(programId("IID")),
                java.util.List.of()))).hasFieldOrPropertyWithValue("code", "OFFER_NOT_EDITABLE");
        // RG14 : avec candidature, la suppression devient une clôture.
        apply(student("IID", 5), offer);
        assertThat(offers.delete(manager, offer)).isEqualTo("CLOTUREE");
        assertThat(count("SELECT COUNT(*) FROM offer WHERE id = ?", offer)).isEqualTo(1);
    }

    @Test
    void comptesUnicitesEtConservation() {
        Actor s = student("GI", 2);
        // RG1 : e-mail unique (casse ignorée), mot de passe haché.
        assertThatThrownBy(() -> accounts.registerStudent(new AccountDtos.StudentRegistration("Doublon",
                s.email().toUpperCase(), PASSWORD, "D" + String.format("%07d", seq()), "GI", 2)))
                .hasFieldOrPropertyWithValue("code", "EMAIL_TAKEN");
        assertThat(jdbc.queryForObject("SELECT password_hash FROM account WHERE id = ?", String.class, s.id()))
                .startsWith("$2").doesNotContain(PASSWORD);
        // RG4 : numéro d'étudiant unique ; RG2 : un seul rôle par compte.
        String number = jdbc.queryForObject("SELECT student_number FROM student WHERE account_id = ?", String.class, s.id());
        assertThatThrownBy(() -> accounts.registerStudent(new AccountDtos.StudentRegistration("Autre",
                "autre" + seq() + "@etu.stageensa.example", PASSWORD, number.toLowerCase(), "GI", 2)))
                .hasFieldOrPropertyWithValue("code", "STUDENT_NUMBER_TAKEN");
        assertThat(jdbc.queryForObject("SELECT role FROM account WHERE id = ?", String.class, s.id())).isEqualTo("ETUDIANT");
        assertThatThrownBy(() -> accounts.registerStudent(new AccountDtos.StudentRegistration("Niveau",
                "niveau" + seq() + "@etu.stageensa.example", PASSWORD, "N" + String.format("%07d", seq()), "GI", 6)))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        // RG5 : un compte lié à une candidature est conservé (désactivation seulement).
        Actor manager = company("Agadir", "Tourisme");
        apply(s, publishedOffer(manager, OfferType.STAGE_ETE, 1, LocalDate.of(2027, 7, 1), 2, LocalDate.of(2027, 5, 1), "GI"));
        assertThatThrownBy(() -> accounts.delete(coordinator, s.id())).hasFieldOrPropertyWithValue("code", "ACCOUNT_IN_USE");
        Actor unused = student("GI", 1);
        accounts.delete(coordinator, unused.id());
        assertThat(count("SELECT COUNT(*) FROM account WHERE id = ?", unused.id())).isZero();
        // F3.2, F3.5 : suivi des candidatures et retrait avant acceptation.
        long app = applicationQueries.mine(s).get(0).id();
        applications.withdraw(s, app);
        assertThat(applicationQueries.mine(s).get(0).status()).isEqualTo("RETIREE");
    }

    @Test
    void conventionPdfNumeroteGratificationEtAvenant() throws Exception {
        Actor manager = company("Kénitra", "Automobile");
        Actor tutor = tutor(manager);
        Actor teacher = teacher();
        Actor student = student("IID", 5);
        long offer = pfeOffer(manager, 1);
        long g = applications.confirm(student, acceptedApplication(manager, student, offer)).agreementId();
        // RG25 : une gratification implique un montant mensuel positif.
        assertThatThrownBy(() -> agreements.complete(manager, g, tutor.id(), "Sujet", "Missions", true, null))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        agreements.complete(manager, g, tutor.id(), "Plateforme fictive",
                "1. Analyse de l'existant fictif.\n2) Développer un module fictif.\n- Restitution.", true,
                new BigDecimal("2500.00"));
        agreements.submit(manager, g);
        agreements.decide(coordinator, g, true, null);
        Long doc = jdbc.queryForObject("SELECT generated_document_id FROM agreement WHERE id = ?", Long.class, g);
        byte[] bytes = documents.content(doc);
        java.nio.file.Files.write(java.nio.file.Path.of("target", "convention-exemple.pdf"), bytes);
        String text = new PDFTextStripper().getText(Loader.loadPDF(bytes)).replace(' ', ' ');
        String ref = jdbc.queryForObject("SELECT reference FROM agreement WHERE id = ?", String.class, g);
        assertThat(ref).matches("CONV-2026-\\d{4}");
        assertThat(text).contains(ref).contains("Plateforme fictive").contains(student.name()).contains(tutor.name());
        // Présentation : parties, articles numérotés, missions renumérotées une seule fois, montant et date en français.
        assertThat(text).contains("CONVENTION DE STAGE").contains("Entre les soussignés")
                .contains("Article 1 — Objet").contains("Article 7 — Modification de la convention")
                .contains("1.   Analyse de l'existant fictif.").contains("2.   Développer un module fictif.")
                .contains("3.   Restitution.").doesNotContain("1. 1.").doesNotContain("2) ")
                .contains("2 500,00 MAD").contains("Fait à Khouribga, le 1er octobre 2026").contains("Page 1 / ");
        supervisions.assign(coordinator, g, teacher.id());
        agreements.sign(manager, g, pdfFile("file", "Signée"));
        // RG29 : convention signée figée ; modification par avenant motivé et décidé.
        assertThatThrownBy(() -> agreements.complete(manager, g, tutor.id(), "Autre", "x", false, null))
                .isInstanceOf(ma.ensa.stageensa.shared.error.BusinessException.class);
        assertThatThrownBy(() -> agreements.requestAmendment(manager, g, new AgreementService.AmendmentInput(" ",
                LocalDate.of(2027, 6, 15), null, null, null, null))).hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        long amendment = agreements.requestAmendment(manager, g, new AgreementService.AmendmentInput("Prolongation fictive",
                LocalDate.of(2027, 6, 15), null, null, null, null));
        agreements.decideAmendment(coordinator, g, amendment, true, null);
        assertThat(jdbc.queryForObject("SELECT end_date FROM agreement WHERE id = ?", java.sql.Date.class, g).toLocalDate())
                .isEqualTo(LocalDate.of(2027, 6, 15));
        assertThat(jdbc.queryForObject("SELECT status FROM agreement_amendment WHERE id = ?", String.class, amendment))
                .isEqualTo("APPROUVE");
        // F7.5, RG45 : journal consultable, auteur, date et motif.
        long year = jdbc.queryForObject("SELECT year_id FROM agreement WHERE id = ?", Long.class, g);
        var page = audit.search(year, java.util.Set.of(programId("IID")), "CONVENTION_VALIDEE", 0, 50);
        assertThat(page.items()).isNotEmpty();
        assertThat(page.items().get(0).actor()).contains("Coordination Test");
        assertThat(page.items().get(0).occurredAt()).isNotNull();
    }
}
