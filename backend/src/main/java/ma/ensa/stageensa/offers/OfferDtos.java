package ma.ensa.stageensa.offers;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public final class OfferDtos {

    private OfferDtos() {
    }

    /** F2.1 : saisie d'une offre (la date de fin est calculée à partir du début et de la durée). */
    public record OfferInput(
            @NotBlank(message = "Titre obligatoire.") @Size(max = 160) String title,
            @NotBlank(message = "Description obligatoire.") @Size(max = 8000) String description,
            @Size(max = 4000) String additionalInfo,
            @NotNull(message = "Type obligatoire.") OfferType type,
            @Min(value = 1, message = "Durée invalide.") @Max(value = 12, message = "Durée invalide.") int durationMonths,
            @NotNull(message = "Date de début obligatoire.") LocalDate startDate,
            @NotNull(message = "Date limite obligatoire.") LocalDate deadline,
            @NotBlank(message = "Ville obligatoire.") @Size(max = 80) String city,
            @NotBlank(message = "Lieu obligatoire.") @Size(max = 200) String location,
            @Min(value = 1, message = "Au moins une place.") @Max(value = 100, message = "100 places au plus.") int places,
            @NotEmpty(message = "Au moins une filière.") List<Long> programIds,
            @Size(max = 20, message = "20 compétences au plus.") List<@NotBlank @Size(max = 60) String> skills) {
    }

    /** RG12 : champs modifiables d'une offre publiée. */
    public record PublishedUpdate(@Size(max = 4000) String additionalInfo,
                                  @NotNull(message = "Date limite obligatoire.") LocalDate deadline) {
    }

    public record ReviewDecision(boolean approve, @Size(max = 1000) String reason) {
    }
}
