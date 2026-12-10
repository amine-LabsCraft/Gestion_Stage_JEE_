package ma.ensa.stageensa.shared.security;

import ma.ensa.stageensa.shared.error.BusinessException;

/** Utilisateur authentifié transmis aux services, qui recalculent le périmètre (RG6). */
public record Actor(long id, Role role, String name, String email) {

    public boolean is(Role expected) {
        return role == expected;
    }

    public void require(Role... allowed) {
        for (Role r : allowed) {
            if (role == r) {
                return;
            }
        }
        throw BusinessException.forbidden("Action non autorisée pour ce profil.");
    }

    public static Actor system() {
        return new Actor(0L, null, "Système", null);
    }

    public boolean isSystem() {
        return id == 0L;
    }
}
