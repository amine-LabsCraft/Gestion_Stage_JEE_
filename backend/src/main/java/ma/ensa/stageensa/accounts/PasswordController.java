package ma.ensa.stageensa.accounts;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.ensa.stageensa.shared.security.AccountPrincipal;
import ma.ensa.stageensa.shared.security.SessionRotation;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Accès au compte", description = "Invitation, récupération et changement de mot de passe sous CSRF.")
public class PasswordController {
    private final PasswordService passwords;
    private final SessionRotation rotation;
    private final RecoveryQueue recovery;

    public PasswordController(PasswordService passwords, SessionRotation rotation, RecoveryQueue recovery) {
        this.passwords = passwords;
        this.rotation = rotation;
        this.recovery = recovery;
    }

    public record Forgot(@NotBlank @Email @Size(max = 190) String email) {
    }

    public record Check(@Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String token) {
    }

    public record SetPassword(@Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String token,
                              @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String newPassword) {
    }

    public record ChangePassword(@Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String currentPassword,
                                 @Schema(accessMode = Schema.AccessMode.WRITE_ONLY) String newPassword) {
    }

    @PostMapping("/session/password/forgot")
    @Operation(description = "Réponse uniforme pour toute adresse valide. Au plus trois envois par compte et par heure.")
    @ApiResponse(responseCode = "202", description = "Demande reçue, sans indication sur le compte.")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgot(@Valid @RequestBody Forgot body) {
        recovery.submit(body.email());
    }

    @PostMapping("/session/password/check")
    @Operation(description = "Vérifie le lien sans le consommer et masque l’adresse du titulaire.")
    @ApiResponse(responseCode = "200", description = "Usage et adresse masquée.", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "410", description = "TOKEN_INVALID, lien inconnu, expiré ou utilisé.")
    public PasswordService.Link check(@RequestBody Check body) {
        return passwords.check(body.token());
    }

    @PostMapping("/session/password/set")
    @Operation(description = "Consomme le lien et révoque les autres liens et sessions sans ouvrir de session.")
    @ApiResponse(responseCode = "204", description = "Mot de passe enregistré.")
    @ApiResponse(responseCode = "400", description = "Politique de robustesse non respectée.")
    @ApiResponse(responseCode = "410", description = "TOKEN_INVALID, lien inconnu, expiré ou utilisé.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void set(@RequestBody SetPassword body, HttpServletRequest request, HttpServletResponse response) {
        var updated = passwords.set(body.token(), body.newPassword());
        rotation.renew(updated.accountId(), updated.version(), request, response);
    }

    @PutMapping("/me/password")
    @Operation(description = "Vérifie le secret actuel et renouvelle la session du titulaire.")
    @ApiResponse(responseCode = "204", description = "Mot de passe modifié.")
    @ApiResponse(responseCode = "400", description = "Mot de passe actuel incorrect ou nouveau mot de passe refusé.")
    @ApiResponse(responseCode = "401", description = "Session absente ou expirée.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void change(@AuthenticationPrincipal AccountPrincipal principal, @RequestBody ChangePassword body,
                       HttpServletRequest request, HttpServletResponse response) {
        var updated = passwords.change(principal, body.currentPassword(), body.newPassword());
        rotation.renew(updated.accountId(), updated.version(), request, response);
    }

    @PostMapping("/coordination/teachers/{id}/invitation")
    @Operation(description = "Renvoi réservé aux coordinateurs partageant une filière avec le créateur initial.")
    @ApiResponse(responseCode = "204", description = "Nouvelle invitation en file.")
    @ApiResponse(responseCode = "404", description = "Invitation indisponible ou hors périmètre.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void teacher(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id) {
        passwords.resendTeacher(principal.toActor(), id);
    }

    @PostMapping("/company/members/{id}/invitation")
    @Operation(description = "Le responsable renvoie une invitation à un tuteur de son entreprise.")
    @ApiResponse(responseCode = "204", description = "Nouvelle invitation en file.")
    @ApiResponse(responseCode = "404", description = "Invitation indisponible ou hors périmètre.")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void tutor(@AuthenticationPrincipal AccountPrincipal principal, @PathVariable long id) {
        passwords.resendTutor(principal.toActor(), id);
    }
}
