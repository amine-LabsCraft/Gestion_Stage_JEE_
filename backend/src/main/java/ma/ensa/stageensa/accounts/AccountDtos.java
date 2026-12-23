package ma.ensa.stageensa.accounts;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** DTO explicites du module comptes. */
public final class AccountDtos {

    private AccountDtos() {
    }

    public record StudentRegistration(
            @NotBlank(message = "Nom complet obligatoire.") @Size(max = 160) String fullName,
            @NotBlank(message = "Adresse e-mail obligatoire.") @Email(message = "Adresse e-mail invalide.") @Size(max = 190) String email,
            @NotBlank @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caractères.") String password,
            @NotBlank(message = "Numéro d'étudiant obligatoire.")
            @Pattern(regexp = "^[A-Za-z0-9]{6,20}$", message = "Numéro d'étudiant : 6 à 20 lettres ou chiffres.") String studentNumber,
            @NotBlank(message = "Filière obligatoire.") String programCode,
            @Min(value = 1, message = "Année d'étude invalide.") @Max(value = 6, message = "Année d'étude invalide.") int level) {
    }

    public record CompanyRegistration(
            @NotBlank(message = "Raison sociale obligatoire.") @Size(max = 160) String companyName,
            @NotBlank(message = "Secteur obligatoire.") @Size(max = 80) String sector,
            @NotBlank(message = "Ville obligatoire.") @Size(max = 80) String city,
            @NotBlank(message = "Nom du responsable obligatoire.") @Size(max = 160) String managerName,
            @Size(max = 120) String jobTitle,
            @NotBlank(message = "Adresse e-mail obligatoire.") @Email(message = "Adresse e-mail invalide.") @Size(max = 190) String email,
            @NotBlank @Size(min = 8, max = 72, message = "Le mot de passe doit contenir entre 8 et 72 caractères.") String password) {
    }

    public record TeacherCreation(
            @NotBlank(message = "Nom complet obligatoire.") @Size(max = 160) String fullName,
            @NotBlank @Email(message = "Adresse e-mail invalide.") @Size(max = 190) String email,
            @Size(max = 120) String department) {
    }

    public record TutorCreation(
            @NotBlank(message = "Nom complet obligatoire.") @Size(max = 160) String fullName,
            @NotBlank @Email(message = "Adresse e-mail invalide.") @Size(max = 190) String email,
            @Size(max = 120) String jobTitle) {
    }

    /** Profil personnel complet : un champ vide ou absent efface la valeur enregistrée, sauf le nom. */
    public record ProfileUpdate(
            @Size(max = 160) String fullName,
            @Pattern(regexp = "^\\s*$|^\\s*\\+?[0-9(][0-9 .()-]{7,27}\\s*$",
                    message = "Numéro de téléphone invalide. Exemple : +212 6 00 00 00 00.") String phone,
            @Email(message = "Adresse e-mail universitaire invalide.") @Size(max = 190) String universityEmail,
            @Pattern(regexp = "^\\s*$|^\\s*[A-Za-z]{1,2} ?[0-9]{4,7}\\s*$",
                    message = "CIN : une ou deux lettres suivies de 4 à 7 chiffres.") String cin,
            @Pattern(regexp = "^\\s*$|^\\s*[0-9]{6,10}\\s*$",
                    message = "Code Apogée : 6 à 10 chiffres.") String apogeeCode,
            @Size(max = 1000) String skills,
            @Size(max = 1000) String links) {
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record Decision(boolean approve, @Size(max = 1000) String reason) {
    }

    public record Activation(boolean active, @Size(max = 1000) String reason) {
    }

    public record IdResponse(long id) {
    }
}
