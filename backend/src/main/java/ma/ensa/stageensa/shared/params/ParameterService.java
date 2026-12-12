package ma.ensa.stageensa.shared.params;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import ma.ensa.stageensa.shared.Sql;
import ma.ensa.stageensa.shared.audit.AuditService;
import ma.ensa.stageensa.shared.error.BusinessException;
import ma.ensa.stageensa.shared.security.Actor;
import ma.ensa.stageensa.shared.time.SchoolTime;
import ma.ensa.stageensa.shared.year.YearService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Table de paramètres versionnée par année (RG46). Une modification crée une nouvelle version
 * et prend effet pour les engagements suivants ; l'historique reste consultable.
 */
@Service
public class ParameterService {

    private final JdbcTemplate jdbc;
    private final YearService years;
    private final AuditService audit;
    private final SchoolTime time;

    public ParameterService(JdbcTemplate jdbc, YearService years, AuditService audit, SchoolTime time) {
        this.jdbc = jdbc;
        this.years = years;
        this.audit = audit;
        this.time = time;
    }

    public record Rules(long yearId, Map<RuleKey, Integer> values) {
        public int get(RuleKey key) {
            Integer v = values.get(key);
            if (v == null) {
                throw new IllegalStateException("Paramètre absent : " + key.key());
            }
            return v;
        }

        public int durationMin(String offerType) {
            return get(RuleKey.valueOf(prefix(offerType) + "_MIN"));
        }

        public int durationMax(String offerType) {
            return get(RuleKey.valueOf(prefix(offerType) + "_MAX"));
        }

        private static String prefix(String offerType) {
            return switch (offerType) {
                case "STAGE_INITIATION" -> "INITIATION";
                case "STAGE_ETE" -> "ETE";
                case "PFE" -> "PFE";
                default -> throw new IllegalArgumentException(offerType);
            };
        }

        public BigDecimal decimal(RuleKey key) {
            return BigDecimal.valueOf(get(key));
        }
    }

    public Rules rules(long yearId) {
        Map<RuleKey, Integer> values = new EnumMap<>(RuleKey.class);
        jdbc.query("""
                SELECT p.param_key, p.param_value FROM rule_parameter p
                JOIN (SELECT param_key, MAX(version_no) v FROM rule_parameter WHERE year_id = ? GROUP BY param_key) last
                  ON last.param_key = p.param_key AND last.v = p.version_no
                WHERE p.year_id = ?""", rs -> {
            RuleKey key = RuleKey.fromKey(rs.getString(1));
            if (key != null) {
                values.put(key, Integer.parseInt(rs.getString(2)));
            }
        }, yearId, yearId);
        return new Rules(yearId, values);
    }

    /**
     * RG46 : valeurs en vigueur à un instant donné, d'après l'historique versionné (dernière version modifiée au plus
     * tard à cet instant). Sert à figer le barème d'un engagement passé, par exemple un PV rectifié (D09).
     */
    public Rules rulesAt(long yearId, Instant at) {
        Map<RuleKey, Integer> values = new EnumMap<>(RuleKey.class);
        jdbc.query("""
                SELECT p.param_key, p.param_value FROM rule_parameter p
                WHERE p.year_id = ? AND p.version_no = (
                  SELECT COALESCE(MAX(CASE WHEN r.changed_at <= ? THEN r.version_no END), MIN(r.version_no))
                  FROM rule_parameter r WHERE r.year_id = p.year_id AND r.param_key = p.param_key)""", rs -> {
            RuleKey key = RuleKey.fromKey(rs.getString(1));
            if (key != null) {
                values.put(key, Integer.parseInt(rs.getString(2)));
            }
        }, yearId, Sql.utc(at));
        return new Rules(yearId, values);
    }

    public record ParameterView(String key, String label, int value, int version, int min, int max,
                                Instant changedAt, String changedBy) {
    }

    public List<ParameterView> list(long yearId) {
        Map<String, ParameterView> byKey = new HashMap<>();
        jdbc.query("""
                SELECT p.param_key, p.param_value, p.version_no, p.changed_at, a.full_name
                FROM rule_parameter p LEFT JOIN account a ON a.id = p.changed_by
                WHERE p.year_id = ? ORDER BY p.param_key, p.version_no""", rs -> {
            RuleKey key = RuleKey.fromKey(rs.getString(1));
            if (key != null) {
                byKey.put(key.key(), new ParameterView(key.key(), key.label(), Integer.parseInt(rs.getString(2)),
                        rs.getInt(3), key.min(), key.max(), rs.getObject(4, java.time.LocalDateTime.class)
                        .toInstant(java.time.ZoneOffset.UTC), rs.getString(5)));
            }
        }, yearId);
        List<ParameterView> result = new ArrayList<>();
        for (RuleKey k : RuleKey.values()) {
            if (byKey.containsKey(k.key())) {
                result.add(byKey.get(k.key()));
            }
        }
        return result;
    }

    /** Modification par un coordinateur avec contrôles de cohérence (plages, seuils, pondérations). */
    @Transactional
    public List<ParameterView> update(Actor actor, long yearId, Map<String, Integer> changes) {
        years.lockForMutation(yearId);
        jdbc.query("SELECT id FROM rule_parameter WHERE year_id = ? FOR UPDATE", rs -> { }, yearId);
        Rules current = rules(yearId);
        Map<RuleKey, Integer> next = new EnumMap<>(current.values());
        for (Map.Entry<String, Integer> e : changes.entrySet()) {
            RuleKey key = RuleKey.fromKey(e.getKey());
            if (key == null) {
                throw BusinessException.invalidField(e.getKey(), "Paramètre inconnu.");
            }
            Integer value = e.getValue();
            if (value == null || value < key.min() || value > key.max()) {
                throw BusinessException.invalidField(e.getKey(),
                        "Valeur attendue entre " + key.min() + " et " + key.max() + ".");
            }
            next.put(key, value);
        }
        validateConsistency(next);
        Instant now = time.now();
        for (Map.Entry<String, Integer> e : changes.entrySet()) {
            RuleKey key = RuleKey.fromKey(e.getKey());
            if (current.values().get(key).equals(e.getValue())) {
                continue;
            }
            Integer version = jdbc.queryForObject(
                    "SELECT COALESCE(MAX(version_no), 0) + 1 FROM rule_parameter WHERE year_id = ? AND param_key = ?",
                    Integer.class, yearId, key.key());
            jdbc.update("""
                    INSERT INTO rule_parameter (year_id, param_key, param_value, version_no, changed_by, changed_at)
                    VALUES (?, ?, ?, ?, ?, ?)""", yearId, key.key(), String.valueOf(e.getValue()), version,
                    actor.id(), ma.ensa.stageensa.shared.Sql.utc(now));
            audit.record(actor, "PARAMETRE_MODIFIE", "PARAMETRE", null, yearId, null, null,
                    key.key() + " : " + current.values().get(key) + " → " + e.getValue());
        }
        return list(yearId);
    }

    private static void validateConsistency(Map<RuleKey, Integer> v) {
        String[][] pairs = {{"INITIATION_MIN", "INITIATION_MAX"}, {"ETE_MIN", "ETE_MAX"}, {"PFE_MIN", "PFE_MAX"}};
        for (String[] p : pairs) {
            if (v.get(RuleKey.valueOf(p[0])) > v.get(RuleKey.valueOf(p[1]))) {
                throw BusinessException.invalidField(RuleKey.valueOf(p[0]).key(),
                        "La durée minimale doit être inférieure ou égale à la durée maximale.");
            }
        }
        if (v.get(RuleKey.JURY_WEIGHT) + v.get(RuleKey.TUTOR_WEIGHT) != 100) {
            throw BusinessException.invalidField(RuleKey.JURY_WEIGHT.key(), "La somme des pondérations doit valoir 100 %.");
        }
        int pass = v.get(RuleKey.PASS_THRESHOLD);
        int ab = v.get(RuleKey.ASSEZ_BIEN_THRESHOLD);
        int b = v.get(RuleKey.BIEN_THRESHOLD);
        int tb = v.get(RuleKey.TRES_BIEN_THRESHOLD);
        if (!(pass < ab && ab < b && b < tb)) {
            throw BusinessException.invalidField(RuleKey.PASS_THRESHOLD.key(),
                    "Les seuils doivent être strictement croissants (admission < assez bien < bien < très bien).");
        }
    }

    /** Copie les dernières valeurs d'une année vers une nouvelle année. */
    @Transactional
    public void copy(long fromYearId, long toYearId) {
        Rules source = rules(fromYearId);
        Instant now = time.now();
        source.values().forEach((k, value) -> jdbc.update("""
                INSERT INTO rule_parameter (year_id, param_key, param_value, version_no, changed_by, changed_at)
                VALUES (?, ?, ?, 1, NULL, ?)""", toYearId, k.key(), String.valueOf(value), ma.ensa.stageensa.shared.Sql.utc(now)));
    }
}
