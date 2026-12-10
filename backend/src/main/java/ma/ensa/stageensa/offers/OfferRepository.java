package ma.ensa.stageensa.offers;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Offer o where o.id = :id")
    Optional<Offer> lockById(@Param("id") Long id);

    @Query("select o.id from Offer o where o.status = ma.ensa.stageensa.offers.OfferStatus.PUBLIEE and o.deadline < :today")
    List<Long> findExpiredPublished(@Param("today") LocalDate today);
}
