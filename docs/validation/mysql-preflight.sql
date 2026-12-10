-- Schéma jetable de vérification. Les migrations applicatives seront écrites en P02.
CREATE TABLE student (id BIGINT PRIMARY KEY) ENGINE=InnoDB;

CREATE TABLE application (
    id BIGINT PRIMARY KEY,
    student_id BIGINT NOT NULL,
    year_id BIGINT NOT NULL,
    offer_type VARCHAR(24) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    offer_id BIGINT NOT NULL,
    status VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    confirmed_guard TINYINT GENERATED ALWAYS AS (
        CASE WHEN status = 'CONFIRMEE' THEN 1 ELSE NULL END
    ) STORED,
    UNIQUE KEY uq_application_offer (student_id, offer_id),
    UNIQUE KEY uq_application_confirmation (student_id, year_id, offer_type, confirmed_guard),
    FOREIGN KEY (student_id) REFERENCES student (id)
) ENGINE=InnoDB;

CREATE TABLE agreement (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    application_id BIGINT NOT NULL UNIQUE,
    reference_number VARCHAR(20) NOT NULL UNIQUE,
    FOREIGN KEY (application_id) REFERENCES application (id)
) ENGINE=InnoDB;

CREATE TABLE agreement_number (
    year_number SMALLINT PRIMARY KEY,
    sequence_value INT NOT NULL CHECK (sequence_value > 0)
) ENGINE=InnoDB;

CREATE TABLE room (id BIGINT PRIMARY KEY) ENGINE=InnoDB;
CREATE TABLE teacher (id BIGINT PRIMARY KEY) ENGINE=InnoDB;
CREATE TABLE defense (id BIGINT PRIMARY KEY) ENGINE=InnoDB;

CREATE TABLE room_booking (
    defense_id BIGINT PRIMARY KEY,
    room_id BIGINT NOT NULL,
    starts_at DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    CONSTRAINT ck_room_booking_interval CHECK (ends_at > starts_at),
    KEY ix_room_period (room_id, starts_at, ends_at),
    FOREIGN KEY (defense_id) REFERENCES defense (id),
    FOREIGN KEY (room_id) REFERENCES room (id)
) ENGINE=InnoDB;

CREATE TABLE teacher_booking (
    defense_id BIGINT NOT NULL,
    teacher_id BIGINT NOT NULL,
    starts_at DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    PRIMARY KEY (defense_id, teacher_id),
    CONSTRAINT ck_teacher_booking_interval CHECK (ends_at > starts_at),
    KEY ix_teacher_period (teacher_id, starts_at, ends_at),
    FOREIGN KEY (defense_id) REFERENCES defense (id),
    FOREIGN KEY (teacher_id) REFERENCES teacher (id)
) ENGINE=InnoDB;

INSERT INTO student VALUES (1), (2);

INSERT INTO application (id, student_id, year_id, offer_type, offer_id, status) VALUES
    (1, 1, 1, 'PFE', 10, 'CONFIRMEE'),
    (2, 1, 1, 'PFE', 11, 'ANNULEE'),
    (3, 1, 1, 'PFE', 12, 'RETIREE'),
    (4, 1, 1, 'STAGE_ETE', 13, 'CONFIRMEE'),
    (5, 1, 2, 'PFE', 14, 'CONFIRMEE'),
    (6, 2, 1, 'PFE', 15, 'ACCEPTEE'),
    (7, 2, 1, 'PFE', 16, 'ACCEPTEE');

INSERT INTO room VALUES (1), (2);
INSERT INTO teacher VALUES (1), (2), (3), (4), (5), (6);
INSERT INTO defense VALUES (101), (102), (103), (201), (202), (301), (302);

DELIMITER //
-- Échantillon exécutable du protocole de création P08. L’appelant ouvre la transaction.
CREATE PROCEDURE book_defense(
    IN p_defense BIGINT, IN p_room BIGINT,
    IN p_t1 BIGINT, IN p_t2 BIGINT, IN p_t3 BIGINT,
    IN p_start DATETIME(6), IN p_end DATETIME(6)
)
BEGIN
    DECLARE v_locked BIGINT;
    IF p_t1 >= p_t2 OR p_t2 >= p_t3 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'JURY_ORDER_REQUIRED';
    END IF;
    SELECT id INTO v_locked FROM defense WHERE id = p_defense FOR UPDATE;
    SELECT id INTO v_locked FROM room WHERE id = p_room FOR UPDATE;
    SELECT id INTO v_locked FROM teacher WHERE id = p_t1 FOR UPDATE;
    SELECT id INTO v_locked FROM teacher WHERE id = p_t2 FOR UPDATE;
    SELECT id INTO v_locked FROM teacher WHERE id = p_t3 FOR UPDATE;

    IF EXISTS (
        SELECT 1 FROM room_booking
        WHERE room_id = p_room AND starts_at < p_end AND ends_at > p_start
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BOOKING_CONFLICT_ROOM';
    END IF;

    IF EXISTS (
        SELECT 1 FROM teacher_booking
        WHERE teacher_id IN (p_t1, p_t2, p_t3) AND starts_at < p_end AND ends_at > p_start
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BOOKING_CONFLICT_TEACHER';
    END IF;

    INSERT INTO room_booking VALUES (p_defense, p_room, p_start, p_end);
    INSERT INTO teacher_booking VALUES
        (p_defense, p_t1, p_start, p_end),
        (p_defense, p_t2, p_start, p_end),
        (p_defense, p_t3, p_start, p_end);
END //
DELIMITER ;
