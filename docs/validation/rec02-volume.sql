-- REC-02 : volume fictif ajouté à stageensa_demo (base relançable). 500 étudiants, 2 000 candidatures.
SET @y := (SELECT id FROM academic_year WHERE is_current = 1);
SET @hash := (SELECT password_hash FROM account WHERE role = 'ETUDIANT' ORDER BY id LIMIT 1);
SET @cv := (SELECT id FROM document WHERE kind = 'CV' ORDER BY id LIMIT 1);
SET @lt := (SELECT id FROM document WHERE kind = 'LETTRE' ORDER BY id LIMIT 1);
SET SESSION cte_max_recursion_depth = 1000;
INSERT INTO account (email, email_normalized, password_hash, role, full_name, active, created_at)
WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 500)
SELECT CONCAT('perf.', LPAD(i, 3, '0'), '@etu.stageensa.example'), CONCAT('perf.', LPAD(i, 3, '0'), '@etu.stageensa.example'),
       @hash, 'ETUDIANT', CONCAT('Étudiant Volume ', LPAD(i, 3, '0')), 1, UTC_TIMESTAMP(6) FROM n;
INSERT INTO student (account_id, student_number)
SELECT id, CONCAT('PERF', SUBSTRING(email, 6, 3)) FROM account WHERE email LIKE 'perf.%@etu.stageensa.example';
INSERT INTO enrollment (student_id, year_id, program_id, level, final_year)
SELECT a.id, @y, MOD(CAST(SUBSTRING(a.email, 6, 3) AS UNSIGNED), 5) + 1, 5, 1
FROM account a WHERE a.email LIKE 'perf.%@etu.stageensa.example';
CREATE TEMPORARY TABLE po AS
SELECT id, type, ROW_NUMBER() OVER (ORDER BY id) - 1 AS rn FROM offer WHERE year_id = @y AND status = 'PUBLIEE';
SET @n := (SELECT COUNT(*) FROM po);
INSERT INTO application (student_id, enrollment_id, offer_id, year_id, offer_type, status, cv_document_id, letter_document_id, submitted_at, updated_at)
SELECT a.id, e.id, po.id, @y, po.type, IF(k.k = 1, 'EN_EXAMEN', 'SOUMISE'), @cv, @lt, UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM account a
JOIN enrollment e ON e.student_id = a.id AND e.year_id = @y
JOIN (SELECT 0 AS k UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3) k
JOIN po ON po.rn = MOD(CAST(SUBSTRING(a.email, 6, 3) AS UNSIGNED) + k.k * 3, @n)
WHERE a.email LIKE 'perf.%@etu.stageensa.example';
SELECT (SELECT COUNT(*) FROM student) AS etudiants, (SELECT COUNT(*) FROM application) AS candidatures,
       (SELECT COUNT(*) FROM enrollment WHERE year_id = @y) AS inscrits_annee_courante;
