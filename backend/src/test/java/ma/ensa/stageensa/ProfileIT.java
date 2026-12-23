package ma.ensa.stageensa;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import ma.ensa.stageensa.accounts.AccountDtos;
import ma.ensa.stageensa.accounts.ProfileService;
import ma.ensa.stageensa.shared.security.AccountUserDetailsService;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.support.IntegrationTest;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.web.servlet.MockMvc;

/** Profil personnel (F1.5) : tous les rôles, données privées, code Apogée réservé aux étudiants, photo, migration V4. */
@AutoConfigureMockMvc
class ProfileIT extends IntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ProfileService profiles;
    @Autowired AccountUserDetailsService users;

    private static AccountDtos.ProfileUpdate contact(String phone, String email, String cin, String apogee) {
        return new AccountDtos.ProfileUpdate(null, phone, email, cin, apogee, null, null);
    }

    private UserDetails as(Actor actor) {
        return users.loadUserByUsername(actor.email());
    }

    private static MockMultipartFile photo() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(500, 300, BufferedImage.TYPE_INT_RGB), "png", out);
        return new MockMultipartFile("file", "portrait.png", "image/png", out.toByteArray());
    }

    @Test
    void chaqueRoleEnregistreSesCoordonnees() {
        Actor manager = company("Khouribga", "Informatique");
        for (Actor actor : new Actor[] {student("IID", 5), teacher(), coordinator, manager, tutor(manager)}) {
            profiles.update(actor, contact("+212 600 00 00 00", "contact@universite.stageensa.example", "zz 12345", null));
            assertThat(profiles.get(actor)).isEqualTo(new ProfileService.Profile("+212 600 00 00 00",
                    "contact@universite.stageensa.example", "ZZ12345", null, null));
            profiles.update(actor, contact(" ", "", null, null));
            assertThat(profiles.get(actor)).isEqualTo(new ProfileService.Profile(null, null, null, null, null));
        }
    }

    @Test
    void codeApogeeReserveAuxEtudiantsEtUnique() {
        Actor first = student("IID", 5);
        Actor second = student("IID", 5);
        profiles.update(first, contact(null, null, null, "99123456"));
        profiles.update(first, contact(null, null, null, "99123456"));
        assertThat(profiles.get(first).apogeeCode()).isEqualTo("99123456");
        assertThatThrownBy(() -> profiles.update(second, contact("+212 600 00 00 09", null, null, "99123456")))
                .hasFieldOrPropertyWithValue("code", "APOGEE_TAKEN");
        // Le refus annule toute la modification.
        assertThat(profiles.get(second)).isEqualTo(new ProfileService.Profile(null, null, null, null, null));
        assertThatThrownBy(() -> profiles.update(teacher(), contact(null, null, null, "99123457")))
                .hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
        assertThatThrownBy(() -> profiles.update(coordinator, new AccountDtos.ProfileUpdate("Autre Nom", null, null, null,
                null, null, null))).hasFieldOrPropertyWithValue("code", "VALIDATION_ERROR");
    }

    @Test
    void valeursInvalidesRefuseesParLApi() throws Exception {
        UserDetails me = as(student("IID", 5));
        String[][] bad = {{"phone", "abc"}, {"universityEmail", "pas-une-adresse"}, {"cin", "123456"}, {"apogeeCode", "12"}};
        for (String[] b : bad) {
            mvc.perform(put("/api/v1/me/profile").with(user(me)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"" + b[0] + "\":\"" + b[1] + "\"}")).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value(b[0]));
        }
    }

    @Test
    void donneesPrivees() throws Exception {
        Actor owner = student("IID", 5);
        profiles.update(owner, contact("+212 600 00 00 77", null, "ZZ777777", "99777777"));
        mvc.perform(get("/api/v1/me/profile")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me/photo")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/me/profile").with(user(as(student("IID", 5))))).andExpect(status().isOk())
                .andExpect(jsonPath("$.cin").doesNotExist());
        // La session, relue par chaque écran, ne transporte ni CIN ni téléphone ; la liste des comptes non plus.
        String session = mvc.perform(get("/api/v1/session/me").with(user(as(owner)))).andReturn().getResponse().getContentAsString();
        String list = mvc.perform(get("/api/v1/coordination/accounts?size=100").with(user(as(coordinator))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(session + list).contains(owner.email()).doesNotContain("ZZ777777").doesNotContain("00 00 77");
    }

    @Test
    void photoAjouteeRemplaceePuisSupprimee() throws Exception {
        UserDetails me = as(teacher());
        mvc.perform(get("/api/v1/me/photo").with(user(me))).andExpect(status().isNotFound());
        mvc.perform(multipart("/api/v1/me/photo").file(photo()).with(user(me)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.photoVersion").value(1));
        mvc.perform(multipart("/api/v1/me/photo").file(photo()).with(user(me)).with(csrf()))
                .andExpect(jsonPath("$.photoVersion").value(2));
        mvc.perform(get("/api/v1/me/photo").with(user(me))).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andExpect(header().string("Cache-Control", "private, no-store"));
        mvc.perform(get("/api/v1/session/me").with(user(me))).andExpect(jsonPath("$.photoVersion").value(2));
        mvc.perform(multipart("/api/v1/me/photo").file(pdfFile("file", "faux")).with(user(me)).with(csrf()))
                .andExpect(status().isUnsupportedMediaType());
        mvc.perform(multipart("/api/v1/me/photo").file(new MockMultipartFile("file", "x.png", "image/png",
                new byte[2 * 1024 * 1024 + 1])).with(user(me)).with(csrf())).andExpect(status().isPayloadTooLarge());
        mvc.perform(multipart("/api/v1/me/photo").file(photo()).with(user(me))).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/me/photo").with(user(me)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me/photo").with(user(me))).andExpect(status().isNotFound());
    }

    @Test
    void suppressionDuCompteEffaceLeProfil() {
        Actor student = student("IID", 5);
        profiles.update(student, contact("+212 600 00 00 00", null, "ZZ55555", null));
        accounts.delete(coordinator, student.id());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM account_profile WHERE account_id = ?", Long.class,
                student.id())).isZero();
    }

    /** V4 sur une base déjà remplie en V3 : le téléphone de l'étudiant suit son compte. */
    @Test
    void migrationV4ReprendLesTelephones() {
        assertThat(jdbc.queryForObject("SELECT DATABASE()", String.class)).endsWith("_test");
        flyway.clean();
        try {
            Flyway.configure().configuration(flyway.getConfiguration()).target(MigrationVersion.fromVersion("3")).load().migrate();
            jdbc.update("""
                    INSERT INTO account (email, email_normalized, password_hash, role, full_name, active, created_at)
                    VALUES ('v3@etu.stageensa.example', 'v3@etu.stageensa.example', '$2a$fictif', 'ETUDIANT', 'Compte V3', 1,
                      UTC_TIMESTAMP(6))""");
            Long id = jdbc.queryForObject("SELECT id FROM account WHERE email = 'v3@etu.stageensa.example'", Long.class);
            jdbc.update("INSERT INTO student (account_id, student_number, phone) VALUES (?, 'V3000001', '0600000003')", id);
            flyway.migrate();
            assertThat(jdbc.queryForObject("SELECT phone FROM account_profile WHERE account_id = ?", String.class, id))
                    .isEqualTo("0600000003");
            assertThat(jdbc.queryForObject("SELECT student_number FROM student WHERE account_id = ?", String.class, id))
                    .isEqualTo("V3000001");
        } finally {
            flyway.clean();
            flyway.migrate();
            accounts.bootstrapCoordinator("coordination@stageensa.example", PASSWORD, "Coordination Test");
        }
    }
}
