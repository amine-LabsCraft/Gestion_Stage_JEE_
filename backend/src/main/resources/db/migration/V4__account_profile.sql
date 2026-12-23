-- Profil personnel commun à tous les rôles. Migration additive : aucune colonne existante n'est modifiée ni supprimée.
-- La CIN et la photo ne sont lues que par leur propriétaire (ProfileService).
CREATE TABLE account_profile (
  account_id       BIGINT PRIMARY KEY,
  phone            VARCHAR(30) NULL,
  university_email VARCHAR(190) NULL,
  cin              VARCHAR(9) CHARACTER SET ascii COLLATE ascii_bin NULL,
  photo            MEDIUMBLOB NULL,
  photo_version    INT NOT NULL DEFAULT 0,
  updated_at       DATETIME(6) NOT NULL,
  CONSTRAINT ck_profile_cin CHECK (cin IS NULL OR REGEXP_LIKE(cin, '^[A-Z]{1,2}[0-9]{4,7}$', 'c')),
  CONSTRAINT fk_profile_account FOREIGN KEY (account_id) REFERENCES account(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Les téléphones déjà saisis par les étudiants suivent leur compte. La colonne student.phone n'est plus lue.
INSERT INTO account_profile (account_id, phone, updated_at)
SELECT account_id, phone, UTC_TIMESTAMP(6) FROM student WHERE phone IS NOT NULL;

-- Code Apogée : attribué par l'université aux étudiants uniquement.
ALTER TABLE student
  ADD COLUMN apogee_code VARCHAR(10) CHARACTER SET ascii COLLATE ascii_bin NULL,
  ADD CONSTRAINT uq_student_apogee UNIQUE (apogee_code),
  ADD CONSTRAINT ck_student_apogee CHECK (apogee_code IS NULL OR REGEXP_LIKE(apogee_code, '^[0-9]{6,10}$'));
