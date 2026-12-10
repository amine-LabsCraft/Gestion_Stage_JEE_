package ma.ensa.stageensa.demo;

/** Signale un seed de démonstration en cours : les tâches planifiées s'abstiennent pendant l'horloge simulée. */
public final class DemoSeedLock {

    private static volatile boolean active;

    private DemoSeedLock() {
    }

    public static boolean active() {
        return active;
    }

    static void set(boolean value) {
        active = value;
    }
}
