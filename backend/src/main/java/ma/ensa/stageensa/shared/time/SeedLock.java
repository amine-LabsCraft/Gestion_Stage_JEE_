package ma.ensa.stageensa.shared.time;

/** Signale un seed de démonstration en cours : les tâches planifiées s'abstiennent pendant l'horloge simulée. */
public final class SeedLock {

    private static volatile boolean active;

    private SeedLock() {
    }

    public static boolean active() {
        return active;
    }

    public static void set(boolean value) {
        active = value;
    }
}
