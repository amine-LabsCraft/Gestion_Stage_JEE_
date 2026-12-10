package ma.ensa.stageensa.demo;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Horloge du profil démo. Elle suit l'heure système, sauf pendant le seed où elle est fixée sur les instants
 * simulés de l'historique fictif ; elle revient ensuite à l'heure système (aucune date système modifiée).
 */
public class DemoClock extends Clock {

    private final AtomicReference<Instant> fixed = new AtomicReference<>();

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        Instant f = fixed.get();
        return f != null ? f : Instant.now();
    }

    public void set(Instant instant) {
        fixed.set(instant);
    }

    public void reset() {
        fixed.set(null);
    }

    public boolean simulated() {
        return fixed.get() != null;
    }
}
