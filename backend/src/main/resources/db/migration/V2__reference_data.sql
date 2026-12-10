-- Données de référence non personnelles : filières, salles, grille, année courante et paramètres initiaux (RG46).

INSERT INTO program (code, label, years_count) VALUES
  ('IID',  'Informatique et Ingénierie des Données', 5),
  ('GI',   'Génie Informatique', 5),
  ('GE',   'Génie Électrique', 5),
  ('GPEE', 'Génie des Procédés, de l''Énergie et de l''Environnement', 5),
  ('RST',  'Réseaux et Systèmes de Télécommunications', 5);

INSERT INTO room (code, label, capacity, active) VALUES
  ('A101', 'Salle A101', 30, 1),
  ('A102', 'Salle A102', 30, 1),
  ('B201', 'Salle B201', 40, 1),
  ('AMPHI1', 'Amphithéâtre 1', 120, 1);

INSERT INTO criterion (code, label, grid_version, position, active) VALUES
  ('TECH', 'Compétences techniques', 1, 1, 1),
  ('AUTONOMIE', 'Autonomie et initiative', 1, 2, 1),
  ('COMMUNICATION', 'Communication écrite et orale', 1, 3, 1),
  ('INTEGRATION', 'Intégration dans l''équipe', 1, 4, 1),
  ('QUALITE', 'Qualité et rigueur du travail', 1, 5, 1);

INSERT INTO academic_year (label, first_year, starts_on, ends_on, status, is_current)
VALUES ('2026-2027', 2026, '2026-09-01', '2027-08-31', 'ACTIVE', 1);

INSERT INTO rule_parameter (year_id, param_key, param_value, version_no, changed_by, changed_at)
SELECT y.id, p.k, p.v, 1, NULL, UTC_TIMESTAMP(6)
FROM academic_year y
JOIN (
  SELECT 'offer.duration.STAGE_INITIATION.min' AS k, '1' AS v UNION ALL
  SELECT 'offer.duration.STAGE_INITIATION.max', '2' UNION ALL
  SELECT 'offer.duration.STAGE_ETE.min', '2' UNION ALL
  SELECT 'offer.duration.STAGE_ETE.max', '3' UNION ALL
  SELECT 'offer.duration.PFE.min', '4' UNION ALL
  SELECT 'offer.duration.PFE.max', '6' UNION ALL
  SELECT 'application.maxActive', '5' UNION ALL
  SELECT 'application.confirmationDays', '7' UNION ALL
  SELECT 'agreement.signatureAlertDays', '7' UNION ALL
  SELECT 'supervision.maxStudents', '8' UNION ALL
  SELECT 'report.intervalDays', '15' UNION ALL
  SELECT 'report.graceDays', '15' UNION ALL
  SELECT 'defense.jurySize', '3' UNION ALL
  SELECT 'defense.slotMinutes', '45' UNION ALL
  SELECT 'finalReport.maxMb', '20' UNION ALL
  SELECT 'grade.max', '20' UNION ALL
  SELECT 'grade.juryWeight', '60' UNION ALL
  SELECT 'grade.tutorWeight', '40' UNION ALL
  SELECT 'grade.pass', '10' UNION ALL
  SELECT 'grade.assezBien', '12' UNION ALL
  SELECT 'grade.bien', '14' UNION ALL
  SELECT 'grade.tresBien', '16'
) p
WHERE y.label = '2026-2027';
