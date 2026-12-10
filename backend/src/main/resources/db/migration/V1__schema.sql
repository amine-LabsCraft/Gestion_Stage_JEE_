-- StageENSA · schéma initial (MySQL 8.4 LTS / InnoDB, compatible 9.x)
-- Instants en DATETIME(6) UTC, dates civiles en DATE (calendrier Africa/Casablanca).

CREATE TABLE program (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  code          VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  label         VARCHAR(160) NOT NULL,
  years_count   INT NOT NULL,
  CONSTRAINT uq_program_code UNIQUE (code),
  CONSTRAINT ck_program_years CHECK (years_count BETWEEN 1 AND 6)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE academic_year (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  label         VARCHAR(9) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  first_year    INT NOT NULL,
  starts_on     DATE NOT NULL,
  ends_on       DATE NOT NULL,
  status        VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  is_current    TINYINT(1) NOT NULL DEFAULT 0,
  archived_at   DATETIME(6) NULL,
  current_guard TINYINT GENERATED ALWAYS AS (CASE WHEN is_current = 1 THEN 1 ELSE NULL END) STORED,
  CONSTRAINT uq_year_label UNIQUE (label),
  CONSTRAINT uq_year_current UNIQUE (current_guard),
  CONSTRAINT ck_year_status CHECK (status IN ('ACTIVE','ARCHIVED')),
  CONSTRAINT ck_year_dates CHECK (ends_on > starts_on)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE room (
  id        BIGINT AUTO_INCREMENT PRIMARY KEY,
  code      VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  label     VARCHAR(120) NOT NULL,
  capacity  INT NOT NULL,
  active    TINYINT(1) NOT NULL DEFAULT 1,
  CONSTRAINT uq_room_code UNIQUE (code),
  CONSTRAINT ck_room_capacity CHECK (capacity > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Fichiers privés : métadonnées séparées du contenu binaire.
CREATE TABLE document (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  kind             VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  filename         VARCHAR(200) NOT NULL,
  content_type     VARCHAR(80) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  size_bytes       BIGINT NOT NULL,
  sha256           CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  owner_account_id BIGINT NULL,
  created_at       DATETIME(6) NOT NULL,
  CONSTRAINT ck_document_kind CHECK (kind IN ('CV','LETTRE','RAPPORT','RAPPORT_FINAL','CONVENTION','CONVENTION_SIGNEE','AVENANT','PROCES_VERBAL')),
  CONSTRAINT ck_document_size CHECK (size_bytes > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE document_content (
  document_id BIGINT PRIMARY KEY,
  content     LONGBLOB NOT NULL,
  CONSTRAINT fk_doc_content FOREIGN KEY (document_id) REFERENCES document(id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE account (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  email            VARCHAR(190) NOT NULL,
  email_normalized VARCHAR(190) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  password_hash    VARCHAR(100) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  role             VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  full_name        VARCHAR(160) NOT NULL,
  active           TINYINT(1) NOT NULL DEFAULT 1,
  created_at       DATETIME(6) NOT NULL,
  deactivated_at   DATETIME(6) NULL,
  CONSTRAINT uq_account_email UNIQUE (email_normalized),
  CONSTRAINT ck_account_role CHECK (role IN ('ETUDIANT','ENTREPRISE','ENSEIGNANT','COORDINATEUR')),
  CONSTRAINT ck_account_hash CHECK (password_hash LIKE '$2%')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE document ADD CONSTRAINT fk_document_owner FOREIGN KEY (owner_account_id) REFERENCES account(id);

CREATE TABLE student (
  account_id     BIGINT PRIMARY KEY,
  student_number VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  phone          VARCHAR(30) NULL,
  skills         VARCHAR(1000) NULL,
  links          VARCHAR(1000) NULL,
  cv_document_id BIGINT NULL,
  CONSTRAINT uq_student_number UNIQUE (student_number),
  CONSTRAINT fk_student_account FOREIGN KEY (account_id) REFERENCES account(id),
  CONSTRAINT fk_student_cv FOREIGN KEY (cv_document_id) REFERENCES document(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE teacher (
  account_id BIGINT PRIMARY KEY,
  department VARCHAR(120) NULL,
  CONSTRAINT fk_teacher_account FOREIGN KEY (account_id) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE coordinator_program (
  account_id BIGINT NOT NULL,
  program_id BIGINT NOT NULL,
  PRIMARY KEY (account_id, program_id),
  CONSTRAINT fk_coord_account FOREIGN KEY (account_id) REFERENCES account(id),
  CONSTRAINT fk_coord_program FOREIGN KEY (program_id) REFERENCES program(id)
) ENGINE=InnoDB;

CREATE TABLE company (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  name              VARCHAR(160) NOT NULL,
  sector            VARCHAR(80) NOT NULL,
  city              VARCHAR(80) NOT NULL,
  validation_status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  decision_reason   VARCHAR(1000) NULL,
  decided_at        DATETIME(6) NULL,
  decided_by        BIGINT NULL,
  created_at        DATETIME(6) NOT NULL,
  CONSTRAINT ck_company_status CHECK (validation_status IN ('EN_ATTENTE','VALIDEE','REFUSEE')),
  CONSTRAINT fk_company_decider FOREIGN KEY (decided_by) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE company_member (
  account_id BIGINT PRIMARY KEY,
  company_id BIGINT NOT NULL,
  is_manager TINYINT(1) NOT NULL,
  job_title  VARCHAR(120) NULL,
  CONSTRAINT fk_member_account FOREIGN KEY (account_id) REFERENCES account(id),
  CONSTRAINT fk_member_company FOREIGN KEY (company_id) REFERENCES company(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE enrollment (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_id  BIGINT NOT NULL,
  year_id     BIGINT NOT NULL,
  program_id  BIGINT NOT NULL,
  level       INT NOT NULL,
  final_year  TINYINT(1) NOT NULL,
  CONSTRAINT uq_enrollment UNIQUE (student_id, year_id),
  CONSTRAINT ck_enrollment_level CHECK (level BETWEEN 1 AND 6),
  CONSTRAINT fk_enrollment_student FOREIGN KEY (student_id) REFERENCES student(account_id),
  CONSTRAINT fk_enrollment_year FOREIGN KEY (year_id) REFERENCES academic_year(id),
  CONSTRAINT fk_enrollment_program FOREIGN KEY (program_id) REFERENCES program(id),
  INDEX ix_enrollment_year_program (year_id, program_id)
) ENGINE=InnoDB;

CREATE TABLE offer (
  id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
  company_id         BIGINT NOT NULL,
  year_id            BIGINT NOT NULL,
  title              VARCHAR(160) NOT NULL,
  description        TEXT NOT NULL,
  additional_info    TEXT NULL,
  type               VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  duration_months    INT NOT NULL,
  start_date         DATE NOT NULL,
  end_date           DATE NOT NULL,
  deadline           DATE NOT NULL,
  city               VARCHAR(80) NOT NULL,
  location           VARCHAR(200) NOT NULL,
  places             INT NOT NULL,
  status             VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  review_round       INT NOT NULL DEFAULT 0,
  refusal_reason     VARCHAR(1000) NULL,
  closed_reason      VARCHAR(32) NULL,
  created_by         BIGINT NOT NULL,
  created_at         DATETIME(6) NOT NULL,
  submitted_at       DATETIME(6) NULL,
  published_at       DATETIME(6) NULL,
  closed_at          DATETIME(6) NULL,
  CONSTRAINT uq_offer_year_type UNIQUE (id, year_id, type),
  CONSTRAINT ck_offer_type CHECK (type IN ('STAGE_INITIATION','STAGE_ETE','PFE')),
  CONSTRAINT ck_offer_status CHECK (status IN ('BROUILLON','EN_ATTENTE','PUBLIEE','REFUSEE','CLOTUREE')),
  CONSTRAINT ck_offer_places CHECK (places > 0),
  CONSTRAINT ck_offer_duration CHECK (duration_months > 0),
  CONSTRAINT ck_offer_dates CHECK (end_date > start_date AND deadline < start_date),
  CONSTRAINT fk_offer_company FOREIGN KEY (company_id) REFERENCES company(id),
  CONSTRAINT fk_offer_year FOREIGN KEY (year_id) REFERENCES academic_year(id),
  CONSTRAINT fk_offer_creator FOREIGN KEY (created_by) REFERENCES account(id),
  INDEX ix_offer_status_deadline (status, deadline),
  INDEX ix_offer_company (company_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE offer_program (
  offer_id   BIGINT NOT NULL,
  program_id BIGINT NOT NULL,
  PRIMARY KEY (offer_id, program_id),
  CONSTRAINT fk_op_offer FOREIGN KEY (offer_id) REFERENCES offer(id) ON DELETE CASCADE,
  CONSTRAINT fk_op_program FOREIGN KEY (program_id) REFERENCES program(id),
  INDEX ix_op_program (program_id)
) ENGINE=InnoDB;

CREATE TABLE offer_skill (
  offer_id BIGINT NOT NULL,
  skill    VARCHAR(60) NOT NULL,
  PRIMARY KEY (offer_id, skill),
  CONSTRAINT fk_os_offer FOREIGN KEY (offer_id) REFERENCES offer(id) ON DELETE CASCADE,
  INDEX ix_os_skill (skill)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Une décision par filière et par tour de validation (RG7, RG9, RG45).
CREATE TABLE offer_review (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  offer_id       BIGINT NOT NULL,
  program_id     BIGINT NOT NULL,
  review_round   INT NOT NULL,
  decision       VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  reason         VARCHAR(1000) NULL,
  coordinator_id BIGINT NOT NULL,
  decided_at     DATETIME(6) NOT NULL,
  CONSTRAINT uq_offer_review UNIQUE (offer_id, program_id, review_round),
  CONSTRAINT ck_offer_review_decision CHECK (decision IN ('APPROUVEE','REFUSEE')),
  CONSTRAINT ck_offer_review_reason CHECK (decision = 'APPROUVEE' OR (reason IS NOT NULL AND CHAR_LENGTH(TRIM(reason)) > 0)),
  CONSTRAINT fk_or_offer FOREIGN KEY (offer_id) REFERENCES offer(id) ON DELETE CASCADE,
  CONSTRAINT fk_or_program FOREIGN KEY (program_id) REFERENCES program(id),
  CONSTRAINT fk_or_coordinator FOREIGN KEY (coordinator_id) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE application (
  id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_id         BIGINT NOT NULL,
  enrollment_id      BIGINT NOT NULL,
  offer_id           BIGINT NOT NULL,
  year_id            BIGINT NOT NULL,
  offer_type         VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  status             VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  message            VARCHAR(2000) NULL,
  cv_document_id     BIGINT NOT NULL,
  letter_document_id BIGINT NOT NULL,
  rejection_reason   VARCHAR(1000) NULL,
  submitted_at       DATETIME(6) NOT NULL,
  updated_at         DATETIME(6) NOT NULL,
  accepted_at        DATETIME(6) NULL,
  expires_at         DATETIME(6) NULL,
  confirmed_at       DATETIME(6) NULL,
  confirmed_guard    TINYINT GENERATED ALWAYS AS (CASE WHEN status = 'CONFIRMEE' THEN 1 ELSE NULL END) STORED,
  CONSTRAINT uq_application_student_offer UNIQUE (student_id, offer_id),
  CONSTRAINT uq_application_confirmed UNIQUE (student_id, year_id, offer_type, confirmed_guard),
  CONSTRAINT ck_application_status CHECK (status IN ('SOUMISE','EN_EXAMEN','ENTRETIEN','ACCEPTEE','REFUSEE','RETIREE','CONFIRMEE','ANNULEE','EXPIREE')),
  CONSTRAINT ck_application_reason CHECK (status <> 'REFUSEE' OR (rejection_reason IS NOT NULL AND CHAR_LENGTH(TRIM(rejection_reason)) > 0)),
  CONSTRAINT ck_application_expiry CHECK (status NOT IN ('ACCEPTEE','CONFIRMEE','EXPIREE') OR expires_at IS NOT NULL),
  CONSTRAINT fk_app_student FOREIGN KEY (student_id) REFERENCES student(account_id),
  CONSTRAINT fk_app_enrollment FOREIGN KEY (enrollment_id) REFERENCES enrollment(id),
  CONSTRAINT fk_app_offer FOREIGN KEY (offer_id, year_id, offer_type) REFERENCES offer(id, year_id, type),
  CONSTRAINT fk_app_cv FOREIGN KEY (cv_document_id) REFERENCES document(id),
  CONSTRAINT fk_app_letter FOREIGN KEY (letter_document_id) REFERENCES document(id),
  INDEX ix_application_offer_status (offer_id, status),
  INDEX ix_application_status_expiry (status, expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE interview (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  application_id BIGINT NOT NULL,
  scheduled_at   DATETIME(6) NOT NULL,
  location       VARCHAR(200) NULL,
  video_link     VARCHAR(300) NULL,
  created_at     DATETIME(6) NOT NULL,
  updated_at     DATETIME(6) NOT NULL,
  CONSTRAINT uq_interview_application UNIQUE (application_id),
  CONSTRAINT ck_interview_place CHECK (location IS NOT NULL OR video_link IS NOT NULL),
  CONSTRAINT fk_interview_application FOREIGN KEY (application_id) REFERENCES application(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Compteur annuel des références CONV-ANNEE-NNNN (RG30).
CREATE TABLE agreement_number (
  year_value     INT PRIMARY KEY,
  sequence_value INT NOT NULL
) ENGINE=InnoDB;

CREATE TABLE agreement (
  id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
  application_id        BIGINT NOT NULL,
  student_id            BIGINT NOT NULL,
  company_id            BIGINT NOT NULL,
  year_id               BIGINT NOT NULL,
  program_id            BIGINT NOT NULL,
  offer_type            VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  status                VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  reference             VARCHAR(20) CHARACTER SET ascii COLLATE ascii_bin NULL,
  tutor_account_id      BIGINT NULL,
  subject               VARCHAR(300) NULL,
  missions              TEXT NULL,
  start_date            DATE NOT NULL,
  end_date              DATE NOT NULL,
  has_stipend           TINYINT(1) NOT NULL DEFAULT 0,
  monthly_stipend       DECIMAL(10,2) NULL,
  submission_round      INT NOT NULL DEFAULT 0,
  refusal_reason        VARCHAR(1000) NULL,
  cancel_reason         VARCHAR(1000) NULL,
  snapshot_json         TEXT NULL,
  generated_document_id BIGINT NULL,
  signed_document_id    BIGINT NULL,
  created_at            DATETIME(6) NOT NULL,
  updated_at            DATETIME(6) NOT NULL,
  submitted_at          DATETIME(6) NULL,
  validated_at          DATETIME(6) NULL,
  validated_by          BIGINT NULL,
  signed_at             DATETIME(6) NULL,
  CONSTRAINT uq_agreement_application UNIQUE (application_id),
  CONSTRAINT uq_agreement_reference UNIQUE (reference),
  CONSTRAINT ck_agreement_status CHECK (status IN ('BROUILLON','A_VALIDER','VALIDEE','SIGNEE','REFUSEE','ANNULEE')),
  CONSTRAINT ck_agreement_stipend CHECK ((has_stipend = 0 AND monthly_stipend IS NULL) OR (has_stipend = 1 AND monthly_stipend > 0)),
  CONSTRAINT ck_agreement_dates CHECK (end_date > start_date),
  CONSTRAINT ck_agreement_reference CHECK (status NOT IN ('VALIDEE','SIGNEE') OR reference IS NOT NULL),
  CONSTRAINT fk_agr_application FOREIGN KEY (application_id) REFERENCES application(id),
  CONSTRAINT fk_agr_student FOREIGN KEY (student_id) REFERENCES student(account_id),
  CONSTRAINT fk_agr_company FOREIGN KEY (company_id) REFERENCES company(id),
  CONSTRAINT fk_agr_year FOREIGN KEY (year_id) REFERENCES academic_year(id),
  CONSTRAINT fk_agr_program FOREIGN KEY (program_id) REFERENCES program(id),
  CONSTRAINT fk_agr_tutor FOREIGN KEY (tutor_account_id) REFERENCES company_member(account_id),
  CONSTRAINT fk_agr_generated FOREIGN KEY (generated_document_id) REFERENCES document(id),
  CONSTRAINT fk_agr_signed FOREIGN KEY (signed_document_id) REFERENCES document(id),
  CONSTRAINT fk_agr_validator FOREIGN KEY (validated_by) REFERENCES account(id),
  INDEX ix_agreement_year_program_status (year_id, program_id, status),
  INDEX ix_agreement_start (status, start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Avenant : la convention signée et son PDF restent intacts (RG29).
CREATE TABLE agreement_amendment (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  agreement_id    BIGINT NOT NULL,
  version_no      INT NOT NULL,
  reason          VARCHAR(1000) NOT NULL,
  new_end_date    DATE NULL,
  new_subject     VARCHAR(300) NULL,
  new_missions    TEXT NULL,
  new_tutor_id    BIGINT NULL,
  new_stipend     DECIMAL(10,2) NULL,
  status          VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  requested_by    BIGINT NOT NULL,
  requested_at    DATETIME(6) NOT NULL,
  decided_by      BIGINT NULL,
  decided_at      DATETIME(6) NULL,
  decision_reason VARCHAR(1000) NULL,
  CONSTRAINT uq_amendment_version UNIQUE (agreement_id, version_no),
  CONSTRAINT ck_amendment_status CHECK (status IN ('DEMANDE','APPROUVE','REFUSE')),
  CONSTRAINT ck_amendment_stipend CHECK (new_stipend IS NULL OR new_stipend > 0),
  CONSTRAINT fk_amd_agreement FOREIGN KEY (agreement_id) REFERENCES agreement(id),
  CONSTRAINT fk_amd_tutor FOREIGN KEY (new_tutor_id) REFERENCES company_member(account_id),
  CONSTRAINT fk_amd_requester FOREIGN KEY (requested_by) REFERENCES account(id),
  CONSTRAINT fk_amd_decider FOREIGN KEY (decided_by) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Une affectation courante par convention, historique conservé (RG31, RG32).
CREATE TABLE supervision (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  agreement_id  BIGINT NOT NULL,
  teacher_id    BIGINT NOT NULL,
  year_id       BIGINT NOT NULL,
  assigned_at   DATETIME(6) NOT NULL,
  assigned_by   BIGINT NOT NULL,
  ended_at      DATETIME(6) NULL,
  current_guard TINYINT GENERATED ALWAYS AS (CASE WHEN ended_at IS NULL THEN 1 ELSE NULL END) STORED,
  CONSTRAINT uq_supervision_current UNIQUE (agreement_id, current_guard),
  CONSTRAINT fk_sup_agreement FOREIGN KEY (agreement_id) REFERENCES agreement(id),
  CONSTRAINT fk_sup_teacher FOREIGN KEY (teacher_id) REFERENCES teacher(account_id),
  CONSTRAINT fk_sup_year FOREIGN KEY (year_id) REFERENCES academic_year(id),
  CONSTRAINT fk_sup_assigner FOREIGN KEY (assigned_by) REFERENCES account(id),
  INDEX ix_supervision_teacher_year (teacher_id, year_id)
) ENGINE=InnoDB;

CREATE TABLE progress_report (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  agreement_id BIGINT NOT NULL,
  kind         VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  title        VARCHAR(200) NOT NULL,
  document_id  BIGINT NOT NULL,
  submitted_at DATETIME(6) NOT NULL,
  final_guard  TINYINT GENERATED ALWAYS AS (CASE WHEN kind = 'FINAL' THEN 1 ELSE NULL END) STORED,
  CONSTRAINT uq_report_final UNIQUE (agreement_id, final_guard),
  CONSTRAINT ck_report_kind CHECK (kind IN ('AVANCEMENT','FINAL')),
  CONSTRAINT fk_report_agreement FOREIGN KEY (agreement_id) REFERENCES agreement(id),
  CONSTRAINT fk_report_document FOREIGN KEY (document_id) REFERENCES document(id),
  INDEX ix_report_agreement_date (agreement_id, submitted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Commentaires horodatés, sans suppression applicative (RG35).
CREATE TABLE report_comment (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  report_id         BIGINT NOT NULL,
  author_account_id BIGINT NOT NULL,
  author_role       VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  body              VARCHAR(4000) NOT NULL,
  created_at        DATETIME(6) NOT NULL,
  CONSTRAINT ck_comment_role CHECK (author_role IN ('ENCADRANT','TUTEUR')),
  CONSTRAINT fk_comment_report FOREIGN KEY (report_id) REFERENCES progress_report(id),
  CONSTRAINT fk_comment_author FOREIGN KEY (author_account_id) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE criterion (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  code         VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  label        VARCHAR(160) NOT NULL,
  grid_version INT NOT NULL,
  position     INT NOT NULL,
  active       TINYINT(1) NOT NULL DEFAULT 1,
  CONSTRAINT uq_criterion UNIQUE (code, grid_version)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tutor_evaluation (
  id               BIGINT AUTO_INCREMENT PRIMARY KEY,
  agreement_id     BIGINT NOT NULL,
  tutor_account_id BIGINT NOT NULL,
  average          DECIMAL(5,2) NOT NULL,
  comment          VARCHAR(2000) NULL,
  submitted_at     DATETIME(6) NOT NULL,
  CONSTRAINT uq_evaluation_agreement UNIQUE (agreement_id),
  CONSTRAINT ck_evaluation_average CHECK (average >= 0),
  CONSTRAINT fk_eval_agreement FOREIGN KEY (agreement_id) REFERENCES agreement(id),
  CONSTRAINT fk_eval_tutor FOREIGN KEY (tutor_account_id) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE criterion_score (
  evaluation_id BIGINT NOT NULL,
  criterion_id  BIGINT NOT NULL,
  score         DECIMAL(5,2) NOT NULL,
  PRIMARY KEY (evaluation_id, criterion_id),
  CONSTRAINT ck_score_range CHECK (score >= 0),
  CONSTRAINT fk_score_evaluation FOREIGN KEY (evaluation_id) REFERENCES tutor_evaluation(id),
  CONSTRAINT fk_score_criterion FOREIGN KEY (criterion_id) REFERENCES criterion(id)
) ENGINE=InnoDB;

CREATE TABLE defense (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  agreement_id BIGINT NOT NULL,
  year_id      BIGINT NOT NULL,
  program_id   BIGINT NOT NULL,
  status       VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  room_id      BIGINT NULL,
  starts_at    DATETIME(6) NULL,
  ends_at      DATETIME(6) NULL,
  created_at   DATETIME(6) NOT NULL,
  updated_at   DATETIME(6) NOT NULL,
  CONSTRAINT uq_defense_agreement UNIQUE (agreement_id),
  CONSTRAINT ck_defense_status CHECK (status IN ('JURY_CONSTITUE','PLANIFIEE','PV_VALIDE')),
  CONSTRAINT ck_defense_slot CHECK ((starts_at IS NULL AND ends_at IS NULL) OR ends_at > starts_at),
  CONSTRAINT fk_def_agreement FOREIGN KEY (agreement_id) REFERENCES agreement(id),
  CONSTRAINT fk_def_year FOREIGN KEY (year_id) REFERENCES academic_year(id),
  CONSTRAINT fk_def_program FOREIGN KEY (program_id) REFERENCES program(id),
  CONSTRAINT fk_def_room FOREIGN KEY (room_id) REFERENCES room(id)
) ENGINE=InnoDB;

CREATE TABLE jury_member (
  defense_id BIGINT NOT NULL,
  teacher_id BIGINT NOT NULL,
  jury_role  VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  PRIMARY KEY (defense_id, teacher_id),
  CONSTRAINT ck_jury_role CHECK (jury_role IN ('PRESIDENT','ENCADRANT','MEMBRE')),
  CONSTRAINT fk_jury_defense FOREIGN KEY (defense_id) REFERENCES defense(id),
  CONSTRAINT fk_jury_teacher FOREIGN KEY (teacher_id) REFERENCES teacher(account_id),
  INDEX ix_jury_teacher (teacher_id)
) ENGINE=InnoDB;

-- Réservations en intervalles demi-ouverts [starts_at, ends_at) (RG40).
CREATE TABLE room_booking (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  defense_id BIGINT NOT NULL,
  room_id    BIGINT NOT NULL,
  starts_at  DATETIME(6) NOT NULL,
  ends_at    DATETIME(6) NOT NULL,
  CONSTRAINT uq_room_booking_defense UNIQUE (defense_id),
  CONSTRAINT ck_room_booking CHECK (ends_at > starts_at),
  CONSTRAINT fk_rb_defense FOREIGN KEY (defense_id) REFERENCES defense(id),
  CONSTRAINT fk_rb_room FOREIGN KEY (room_id) REFERENCES room(id),
  INDEX ix_room_booking_slot (room_id, starts_at, ends_at)
) ENGINE=InnoDB;

-- Réservation de juré ou indisponibilité déclarée (defense_id NULL).
CREATE TABLE teacher_booking (
  id         BIGINT AUTO_INCREMENT PRIMARY KEY,
  defense_id BIGINT NULL,
  teacher_id BIGINT NOT NULL,
  starts_at  DATETIME(6) NOT NULL,
  ends_at    DATETIME(6) NOT NULL,
  reason     VARCHAR(200) NULL,
  CONSTRAINT uq_teacher_booking UNIQUE (defense_id, teacher_id),
  CONSTRAINT ck_teacher_booking CHECK (ends_at > starts_at),
  CONSTRAINT fk_tb_defense FOREIGN KEY (defense_id) REFERENCES defense(id),
  CONSTRAINT fk_tb_teacher FOREIGN KEY (teacher_id) REFERENCES teacher(account_id),
  INDEX ix_teacher_booking_slot (teacher_id, starts_at, ends_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE jury_grade (
  defense_id BIGINT NOT NULL,
  teacher_id BIGINT NOT NULL,
  grade      DECIMAL(5,2) NOT NULL,
  entered_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  PRIMARY KEY (defense_id, teacher_id),
  CONSTRAINT ck_jury_grade CHECK (grade >= 0),
  CONSTRAINT fk_grade_member FOREIGN KEY (defense_id, teacher_id) REFERENCES jury_member(defense_id, teacher_id)
) ENGINE=InnoDB;

-- Procès-verbal versionné ; une version validée est figée (RG43).
CREATE TABLE minutes (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  defense_id    BIGINT NOT NULL,
  version_no    INT NOT NULL,
  jury_average  DECIMAL(5,2) NOT NULL,
  tutor_grade   DECIMAL(5,2) NOT NULL,
  jury_weight   DECIMAL(5,2) NOT NULL,
  tutor_weight  DECIMAL(5,2) NOT NULL,
  final_grade   DECIMAL(5,2) NOT NULL,
  mention       VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  admitted      TINYINT(1) NOT NULL,
  grades_json   VARCHAR(2000) NOT NULL,
  validated_by  BIGINT NOT NULL,
  validated_at  DATETIME(6) NOT NULL,
  document_id   BIGINT NOT NULL,
  amendment_id  BIGINT NULL,
  CONSTRAINT uq_minutes_version UNIQUE (defense_id, version_no),
  CONSTRAINT ck_minutes_mention CHECK (mention IN ('AJOURNE','PASSABLE','ASSEZ_BIEN','BIEN','TRES_BIEN')),
  CONSTRAINT fk_minutes_defense FOREIGN KEY (defense_id) REFERENCES defense(id),
  CONSTRAINT fk_minutes_validator FOREIGN KEY (validated_by) REFERENCES account(id),
  CONSTRAINT fk_minutes_document FOREIGN KEY (document_id) REFERENCES document(id)
) ENGINE=InnoDB;

CREATE TABLE grade_amendment (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  defense_id      BIGINT NOT NULL,
  teacher_id      BIGINT NOT NULL,
  new_grade       DECIMAL(5,2) NOT NULL,
  reason          VARCHAR(1000) NOT NULL,
  status          VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  requested_by    BIGINT NOT NULL,
  requested_at    DATETIME(6) NOT NULL,
  decided_by      BIGINT NULL,
  decided_at      DATETIME(6) NULL,
  decision_reason VARCHAR(1000) NULL,
  CONSTRAINT ck_grade_amendment_status CHECK (status IN ('DEMANDE','APPROUVEE','REFUSEE')),
  CONSTRAINT ck_grade_amendment_reason CHECK (CHAR_LENGTH(TRIM(reason)) > 0),
  CONSTRAINT fk_ga_member FOREIGN KEY (defense_id, teacher_id) REFERENCES jury_member(defense_id, teacher_id),
  CONSTRAINT fk_ga_requester FOREIGN KEY (requested_by) REFERENCES account(id),
  CONSTRAINT fk_ga_decider FOREIGN KEY (decided_by) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE minutes ADD CONSTRAINT fk_minutes_amendment FOREIGN KEY (amendment_id) REFERENCES grade_amendment(id);

-- Paramètres versionnés par année (RG46).
CREATE TABLE rule_parameter (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  year_id      BIGINT NOT NULL,
  param_key    VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  param_value  VARCHAR(64) NOT NULL,
  version_no   INT NOT NULL,
  changed_by   BIGINT NULL,
  changed_at   DATETIME(6) NOT NULL,
  CONSTRAINT uq_parameter_version UNIQUE (year_id, param_key, version_no),
  CONSTRAINT fk_param_year FOREIGN KEY (year_id) REFERENCES academic_year(id),
  CONSTRAINT fk_param_author FOREIGN KEY (changed_by) REFERENCES account(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notification (
  id           BIGINT AUTO_INCREMENT PRIMARY KEY,
  recipient_id BIGINT NOT NULL,
  event_key    VARCHAR(120) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  title        VARCHAR(200) NOT NULL,
  body         VARCHAR(2000) NOT NULL,
  link         VARCHAR(200) NULL,
  created_at   DATETIME(6) NOT NULL,
  read_at      DATETIME(6) NULL,
  CONSTRAINT uq_notification_event UNIQUE (event_key, recipient_id),
  CONSTRAINT fk_notification_recipient FOREIGN KEY (recipient_id) REFERENCES account(id),
  INDEX ix_notification_recipient (recipient_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE mail_outbox (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  notification_id BIGINT NOT NULL,
  recipient_email VARCHAR(190) NOT NULL,
  subject         VARCHAR(200) NOT NULL,
  body            VARCHAR(4000) NOT NULL,
  status          VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  attempts        INT NOT NULL DEFAULT 0,
  next_attempt_at DATETIME(6) NOT NULL,
  last_error      VARCHAR(500) NULL,
  sent_at         DATETIME(6) NULL,
  created_at      DATETIME(6) NOT NULL,
  CONSTRAINT uq_outbox_notification UNIQUE (notification_id),
  CONSTRAINT ck_outbox_status CHECK (status IN ('EN_ATTENTE','ENVOYE','ECHEC')),
  CONSTRAINT fk_outbox_notification FOREIGN KEY (notification_id) REFERENCES notification(id),
  INDEX ix_outbox_due (status, next_attempt_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Journal append-only des validations, refus et actions importantes (RG45, F7.5).
CREATE TABLE audit_event (
  id          BIGINT AUTO_INCREMENT PRIMARY KEY,
  occurred_at DATETIME(6) NOT NULL,
  actor_id    BIGINT NULL,
  actor_label VARCHAR(160) NOT NULL,
  action      VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  entity_type VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  entity_id   BIGINT NULL,
  year_id     BIGINT NULL,
  program_id  BIGINT NULL,
  reason      VARCHAR(1000) NULL,
  details     VARCHAR(1000) NULL,
  CONSTRAINT fk_audit_actor FOREIGN KEY (actor_id) REFERENCES account(id),
  CONSTRAINT fk_audit_year FOREIGN KEY (year_id) REFERENCES academic_year(id),
  CONSTRAINT fk_audit_program FOREIGN KEY (program_id) REFERENCES program(id),
  INDEX ix_audit_scope (year_id, program_id, occurred_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
