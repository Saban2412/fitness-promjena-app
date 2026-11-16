-- =====================================================================
-- Fitness Promjena - V1__init.sql (shema v1.1, MySQL 8.0)
-- Flyway migracija: pokrece se na VEC KREIRANOJ bazi (utf8mb4).
-- Nema DROP naredbi. Poslije prvog pokretanja ovaj fajl se vise NE mijenja;
-- sve naredne izmjene idu u V2__..., V3__... migracije.
-- Konvencije: InnoDB, vremena u UTC (DATETIME(3)), statusi su ENUM,
-- lozinke i tokeni se cuvaju samo kao hash.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. KORISNICI I AUTENTIKACIJA
-- ---------------------------------------------------------------------

-- email je NULL samo dok je nalog PENDING (klijent ga unosi pri aktivaciji).
-- Efektivno blokiran = status='BLOCKED' AND (blocked_until IS NULL OR blocked_until > UTC_TIMESTAMP()).
CREATE TABLE users (
                       id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                       role              ENUM('ADMIN','TRAINER','CLIENT') NOT NULL,
                       first_name        VARCHAR(100) NOT NULL,
                       last_name         VARCHAR(100) NOT NULL,
                       email             VARCHAR(255) NULL,                -- malim slovima (radi servis)
                       email_verified_at DATETIME(3) NULL,
                       password_hash     VARCHAR(255) NULL,                -- BCrypt/Argon2
                       status            ENUM('PENDING','ACTIVE','BLOCKED') NOT NULL DEFAULT 'PENDING',
                       blocked_until     DATETIME(3) NULL,                 -- NULL + BLOCKED = trajno
                       block_reason      VARCHAR(500) NULL,
                       created_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                       updated_at        DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
                       PRIMARY KEY (id),
                       UNIQUE KEY uq_users_email (email),
                       UNIQUE KEY uq_users_id_role (id, role),             -- cilj za FK-ove koji cuvaju konzistentnost uloge
                       KEY ix_users_role_status (role, status),
                       CONSTRAINT ck_users_activated CHECK (
                           status = 'PENDING' OR (email IS NOT NULL AND password_hash IS NOT NULL)
                           )
) ENGINE=InnoDB;

-- Profil trenera. Kolona role je generisana konstanta 'TRAINER', a slozeni FK (user_id, role)
-- osigurava da profil moze postojati samo za korisnika s ulogom TRAINER.
CREATE TABLE trainers (
                          user_id BIGINT UNSIGNED NOT NULL,
                          role    ENUM('ADMIN','TRAINER','CLIENT') AS ('TRAINER') STORED NOT NULL,
                          phone   VARCHAR(30) NULL,
                          PRIMARY KEY (user_id),
                          CONSTRAINT fk_trainers_user_role FOREIGN KEY (user_id, role)
                              REFERENCES users(id, role) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE clients (
                         user_id                    BIGINT UNSIGNED NOT NULL,
                         role                       ENUM('ADMIN','TRAINER','CLIENT') AS ('CLIENT') STORED NOT NULL,
                         trainer_id                 BIGINT UNSIGNED NOT NULL,   -- trener vidi samo svoje klijente
                         questionnaire_completed_at DATETIME(3) NULL,
                         PRIMARY KEY (user_id),
                         UNIQUE KEY uq_clients_user_trainer (user_id, trainer_id),  -- cilj za slozene FK-ove (workouts, nutrition_plans)
                         KEY ix_clients_trainer (trainer_id),
                         CONSTRAINT fk_clients_user_role FOREIGN KEY (user_id, role)
                             REFERENCES users(id, role) ON DELETE CASCADE,
                         CONSTRAINT fk_clients_trainer FOREIGN KEY (trainer_id)
                             REFERENCES trainers(user_id) ON DELETE RESTRICT
) ENGINE=InnoDB;

-- Jednokratni tokeni: aktivacijski kod, verifikacija e-maila, reset lozinke.
-- U token_hash ide SHA-256 koda; pokusaje ogranicava servis (attempts + rate limit po IP-u).
CREATE TABLE auth_tokens (
                             id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                             user_id    BIGINT UNSIGNED NOT NULL,
                             type       ENUM('ACTIVATION','EMAIL_VERIFY','PASSWORD_RESET') NOT NULL,
                             token_hash CHAR(64) NOT NULL,
                             expires_at DATETIME(3) NOT NULL,
                             used_at    DATETIME(3) NULL,
                             attempts   TINYINT UNSIGNED NOT NULL DEFAULT 0,
                             created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                             PRIMARY KEY (id),
                             UNIQUE KEY uq_auth_tokens_hash (token_hash),
                             KEY ix_auth_tokens_user_type (user_id, type),
                             CONSTRAINT fk_auth_tokens_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- Refresh tokeni za REST API (mobilna aplikacija); rotiraju se pri svakoj upotrebi.
CREATE TABLE refresh_tokens (
                                id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                                user_id      BIGINT UNSIGNED NOT NULL,
                                token_hash   CHAR(64) NOT NULL,
                                device_label VARCHAR(100) NULL,
                                expires_at   DATETIME(3) NOT NULL,
                                revoked_at   DATETIME(3) NULL,
                                created_at   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                PRIMARY KEY (id),
                                UNIQUE KEY uq_refresh_tokens_hash (token_hash),
                                KEY ix_refresh_tokens_user (user_id),
                                CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 2. POCETNI UPITNIK (svako novo slanje = novi zapis, cuva se historija)
-- ---------------------------------------------------------------------

CREATE TABLE client_questionnaires (
                                       id                    BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                                       client_id             BIGINT UNSIGNED NOT NULL,
                                       submitted_at          DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                       birth_date            DATE NOT NULL,                  -- samo informacija za trenera
                                       height_cm             SMALLINT UNSIGNED NOT NULL,
                                       goal                  ENUM('FAT_LOSS','MUSCLE_GAIN','BODY_RECOMPOSITION','STRENGTH',
                             'CONDITIONING','HEALTH_MOBILITY','MAINTENANCE','OTHER') NOT NULL,
                                       goal_other            VARCHAR(255) NULL,
                                       experience_level      ENUM('BEGINNER','INTERMEDIATE','ADVANCED') NOT NULL,
                                       days_per_week         TINYINT UNSIGNED NOT NULL,
                                       preferred_training_days SET('MON','TUE','WED','THU','FRI','SAT','SUN') NULL,
                                       minutes_per_session   SMALLINT UNSIGNED NOT NULL,     -- 30, 45, 60, 90 (90 = 90+)
                                       location              ENUM('HOME','GYM','OUTDOOR','MIXED') NOT NULL,
                                       equipment             JSON NOT NULL,                  -- JSON niz, npr. ["DUMBBELLS","BENCH"]
                                       equipment_other       VARCHAR(255) NULL,
                                       allergies_dislikes    TEXT NULL,
                                       additional_notes      TEXT NULL,
                                       PRIMARY KEY (id),
                                       KEY ix_questionnaires_client (client_id, submitted_at),
                                       CONSTRAINT fk_questionnaires_client FOREIGN KEY (client_id) REFERENCES clients(user_id) ON DELETE CASCADE,
                                       CONSTRAINT ck_q_days      CHECK (days_per_week BETWEEN 1 AND 7),
                                       CONSTRAINT ck_q_minutes   CHECK (minutes_per_session IN (30,45,60,90)),
                                       CONSTRAINT ck_q_height    CHECK (height_cm BETWEEN 100 AND 250),
                                       CONSTRAINT ck_q_goal_other CHECK (goal <> 'OTHER' OR (goal_other IS NOT NULL AND CHAR_LENGTH(TRIM(goal_other)) > 0)),
                                       CONSTRAINT ck_q_equipment_array CHECK (JSON_TYPE(equipment) = 'ARRAY')
) ENGINE=InnoDB;

-- Osjetljivi zdravstveni odgovori (vidi ih samo trener tog klijenta;
-- ne ide u notifikacije, e-mailove ni logove).
-- reviewed_*: trag da je trener pregledao zdravstveno upozorenje.
CREATE TABLE client_health_info (
                                    id                     BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                                    questionnaire_id       BIGINT UNSIGNED NOT NULL,
                                    has_heart_condition    TINYINT(1) NOT NULL,
                                    has_chest_pain         TINYINT(1) NOT NULL,
                                    has_dizziness          TINYINT(1) NOT NULL,
                                    has_bone_joint_problem TINYINT(1) NOT NULL,
                                    takes_medication       TINYINT(1) NOT NULL,
                                    has_other_reason       TINYINT(1) NOT NULL,
                                    limitations_notes      TEXT NULL,
                                    consent_at             DATETIME(3) NOT NULL,
                                    has_warning            TINYINT(1) AS (
    has_heart_condition OR has_chest_pain OR has_dizziness OR
    has_bone_joint_problem OR takes_medication OR has_other_reason
  ) STORED,
                                    reviewed_at            DATETIME(3) NULL,
                                    reviewed_by            BIGINT UNSIGNED NULL,
                                    PRIMARY KEY (id),
                                    UNIQUE KEY uq_health_questionnaire (questionnaire_id),
                                    KEY ix_health_reviewed_by (reviewed_by),
                                    CONSTRAINT fk_health_questionnaire FOREIGN KEY (questionnaire_id)
                                        REFERENCES client_questionnaires(id) ON DELETE CASCADE,
                                    CONSTRAINT fk_health_reviewed_by FOREIGN KEY (reviewed_by)
                                        REFERENCES trainers(user_id) ON DELETE RESTRICT,
                                    CONSTRAINT ck_health_review_pair CHECK ((reviewed_at IS NULL) = (reviewed_by IS NULL))
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 3. BIBLIOTEKA VJEZBI I SABLONI
-- ---------------------------------------------------------------------

-- is_archived: "brisanje" vjezbe ne smije slomiti sablone, pa se samo arhivira.
CREATE TABLE exercises (
                           id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                           trainer_id  BIGINT UNSIGNED NOT NULL,
                           name        VARCHAR(150) NOT NULL,
                           description TEXT NULL,
                           video_url   VARCHAR(500) NULL,                        -- nelistani YouTube link
                           is_archived TINYINT(1) NOT NULL DEFAULT 0,
                           created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                           updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
                           PRIMARY KEY (id),
                           KEY ix_exercises_trainer (trainer_id, is_archived),
                           FULLTEXT KEY ft_exercises_search (name, description),
                           CONSTRAINT fk_exercises_trainer FOREIGN KEY (trainer_id) REFERENCES trainers(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE workout_templates (
                                   id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                                   trainer_id  BIGINT UNSIGNED NOT NULL,
                                   name        VARCHAR(150) NOT NULL,
                                   description TEXT NULL,
                                   is_archived TINYINT(1) NOT NULL DEFAULT 0,
                                   created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                   updated_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
                                   PRIMARY KEY (id),
                                   KEY ix_templates_trainer (trainer_id, is_archived),
                                   CONSTRAINT fk_templates_trainer FOREIGN KEY (trainer_id) REFERENCES trainers(user_id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- NAPOMENA (2.0): provjera da sablon i vjezba pripadaju istom treneru za sada je u servisu
-- (u sistemu postoji jedan trener); s vise trenera dodaje se trainer_id i slozeni FK.
CREATE TABLE template_exercises (
                                    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                                    template_id  BIGINT UNSIGNED NOT NULL,
                                    exercise_id  BIGINT UNSIGNED NOT NULL,
                                    position     SMALLINT UNSIGNED NOT NULL,
                                    rest_seconds SMALLINT UNSIGNED NOT NULL DEFAULT 60,
                                    PRIMARY KEY (id),
                                    UNIQUE KEY uq_template_exercise_pos (template_id, position),
                                    KEY ix_template_exercises_exercise (exercise_id),
                                    CONSTRAINT fk_te_template FOREIGN KEY (template_id) REFERENCES workout_templates(id) ON DELETE CASCADE,
                                    CONSTRAINT fk_te_exercise FOREIGN KEY (exercise_id) REFERENCES exercises(id) ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE template_sets (
                               id                   BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                               template_exercise_id BIGINT UNSIGNED NOT NULL,
                               set_no               TINYINT UNSIGNED NOT NULL,
                               reps                 SMALLINT UNSIGNED NOT NULL,
                               weight_kg            DECIMAL(6,2) NULL,               -- NULL = bez opterecenja
                               PRIMARY KEY (id),
                               UNIQUE KEY uq_template_set_no (template_exercise_id, set_no),
                               CONSTRAINT fk_ts_te FOREIGN KEY (template_exercise_id) REFERENCES template_exercises(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 4. DODIJELJENI TRENINZI (samostalna kopija)
-- ---------------------------------------------------------------------

-- Slozeni FK (client_id, trainer_id) -> clients(user_id, trainer_id): trening moze dodijeliti
-- samo trener kojem klijent pripada.
-- Statusi: ASSIGNED -> IN_PROGRESS -> COMPLETED | STOPPED;
--          ASSIGNED -> SKIPPED | MISSED | CANCELLED (otkazuje trener).
-- source_template_id je samo informativan (namjerno bez FK-a).
CREATE TABLE workouts (
                          id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                          client_id          BIGINT UNSIGNED NOT NULL,
                          trainer_id         BIGINT UNSIGNED NOT NULL,
                          name               VARCHAR(150) NOT NULL,
                          scheduled_at       DATETIME(3) NOT NULL,
                          status             ENUM('ASSIGNED','IN_PROGRESS','COMPLETED','STOPPED','SKIPPED','MISSED','CANCELLED')
                       NOT NULL DEFAULT 'ASSIGNED',
                          started_at         DATETIME(3) NULL,
                          finished_at        DATETIME(3) NULL,
                          trainer_notes      TEXT NULL,
                          reminder_sent_at   DATETIME(3) NULL,                  -- da se podsjetnik ne salje dvaput
                          source_template_id BIGINT UNSIGNED NULL,
                          created_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                          updated_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3),
                          PRIMARY KEY (id),
                          KEY ix_workouts_client (client_id, scheduled_at),
                          KEY ix_workouts_trainer_status (trainer_id, status, scheduled_at),
                          CONSTRAINT fk_workouts_client_trainer FOREIGN KEY (client_id, trainer_id)
                              REFERENCES clients(user_id, trainer_id) ON DELETE CASCADE,
                          CONSTRAINT ck_workouts_status_times CHECK (
                              (status IN ('ASSIGNED','SKIPPED','MISSED','CANCELLED') AND started_at IS NULL AND finished_at IS NULL)
                                  OR (status = 'IN_PROGRESS' AND started_at IS NOT NULL AND finished_at IS NULL)
                                  OR (status IN ('COMPLETED','STOPPED') AND started_at IS NOT NULL
                                  AND finished_at IS NOT NULL AND finished_at >= started_at)
                              )
) ENGINE=InnoDB;

-- Kopija vrijednosti iz biblioteke; source_exercise_id cuva vezu radi historije opterecenja
-- po vjezbi (SET NULL jer je vjezba samo arhivirana, a ne brisana).
CREATE TABLE workout_exercises (
                                   id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                                   workout_id         BIGINT UNSIGNED NOT NULL,
                                   source_exercise_id BIGINT UNSIGNED NULL,
                                   position           SMALLINT UNSIGNED NOT NULL,
                                   name               VARCHAR(150) NOT NULL,
                                   description        TEXT NULL,
                                   video_url          VARCHAR(500) NULL,
                                   rest_seconds       SMALLINT UNSIGNED NOT NULL DEFAULT 60,
                                   PRIMARY KEY (id),
                                   UNIQUE KEY uq_workout_exercise_pos (workout_id, position),
                                   KEY ix_we_source_exercise (source_exercise_id),
                                   CONSTRAINT fk_we_workout FOREIGN KEY (workout_id) REFERENCES workouts(id) ON DELETE CASCADE,
                                   CONSTRAINT fk_we_source_exercise FOREIGN KEY (source_exercise_id) REFERENCES exercises(id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE workout_sets (
                              id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                              workout_exercise_id BIGINT UNSIGNED NOT NULL,
                              set_no              TINYINT UNSIGNED NOT NULL,
                              reps                SMALLINT UNSIGNED NOT NULL,
                              weight_kg           DECIMAL(6,2) NULL,
                              PRIMARY KEY (id),
                              UNIQUE KEY uq_workout_set_no (workout_exercise_id, set_no),
                              CONSTRAINT fk_ws_we FOREIGN KEY (workout_exercise_id) REFERENCES workout_exercises(id) ON DELETE CASCADE
) ENGINE=InnoDB;

-- ---------------------------------------------------------------------
-- 5. NAPREDAK, ISHRANA, NOTIFIKACIJE, BACKUP
-- ---------------------------------------------------------------------

-- Ponovni unos = novi zapis. Mjere moze unijeti klijent ili trener (recorded_by + source).
-- Pocetna tezina iz upitnika postaje prvi zapis (source='QUESTIONNAIRE').
-- Tezina nije obavezna, ali barem jedna vrijednost mora biti unesena.
CREATE TABLE measurements (
                              id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                              client_id   BIGINT UNSIGNED NOT NULL,
                              measured_at DATETIME(3) NOT NULL,
                              weight_kg   DECIMAL(5,2) NULL,
                              chest_cm    DECIMAL(5,1) NULL,
                              waist_cm    DECIMAL(5,1) NULL,
                              hips_cm     DECIMAL(5,1) NULL,
                              arm_cm      DECIMAL(5,1) NULL,
                              thigh_cm    DECIMAL(5,1) NULL,
                              source      ENUM('QUESTIONNAIRE','CLIENT','TRAINER') NOT NULL DEFAULT 'CLIENT',
                              recorded_by BIGINT UNSIGNED NULL,
                              created_at  DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                              PRIMARY KEY (id),
                              KEY ix_measurements_client (client_id, measured_at),
                              KEY ix_measurements_recorded_by (recorded_by),
                              CONSTRAINT fk_measurements_client FOREIGN KEY (client_id) REFERENCES clients(user_id) ON DELETE CASCADE,
                              CONSTRAINT fk_measurements_recorded_by FOREIGN KEY (recorded_by) REFERENCES users(id) ON DELETE SET NULL,
                              CONSTRAINT ck_measurements_weight CHECK (weight_kg IS NULL OR weight_kg BETWEEN 20 AND 400),
                              CONSTRAINT ck_measurements_any CHECK (
                                  COALESCE(weight_kg, chest_cm, waist_cm, hips_cm, arm_cm, thigh_cm) IS NOT NULL
                                  )
) ENGINE=InnoDB;

-- PDF se cuva na disku (van web roota); u bazi je samo putanja.
-- Slozeni FK (client_id, uploaded_by): plan moze dodijeliti samo trener tog klijenta.
-- Najvise jedan "trenutni" plan po klijentu: current_flag je 1 za trenutni plan, a NULL za
-- stare (UNIQUE dozvoljava vise NULL vrijednosti). Servis pri dodjeli novog plana stavlja
-- stari na NULL i novi na 1 u istoj transakciji.
CREATE TABLE nutrition_plans (
                                 id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                                 client_id     BIGINT UNSIGNED NOT NULL,
                                 uploaded_by   BIGINT UNSIGNED NOT NULL,
                                 file_path     VARCHAR(500) NOT NULL,
                                 original_name VARCHAR(255) NOT NULL,
                                 size_bytes    INT UNSIGNED NOT NULL,
                                 current_flag  TINYINT NULL DEFAULT 1,
                                 uploaded_at   DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                                 PRIMARY KEY (id),
                                 UNIQUE KEY uq_nutrition_current (client_id, current_flag),
                                 KEY ix_nutrition_client (client_id, uploaded_at),
                                 CONSTRAINT fk_nutrition_client_trainer FOREIGN KEY (client_id, uploaded_by)
                                     REFERENCES clients(user_id, trainer_id) ON DELETE CASCADE,
                                 CONSTRAINT ck_nutrition_flag CHECK (current_flag IS NULL OR current_flag = 1)
) ENGINE=InnoDB;

-- U notifikacije NE ide nista iz zdravstvenih podataka.
CREATE TABLE notifications (
                               id                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                               user_id            BIGINT UNSIGNED NOT NULL,
                               type               ENUM('WORKOUT_ASSIGNED','WORKOUT_CANCELLED','WORKOUT_REMINDER',
                          'WORKOUT_COMPLETED','WORKOUT_STOPPED','NUTRITION_PLAN_ASSIGNED',
                          'ACCESS_BLOCKED','SYSTEM') NOT NULL,
                               title              VARCHAR(150) NOT NULL,
                               body               VARCHAR(500) NOT NULL,
                               related_workout_id BIGINT UNSIGNED NULL,
                               created_at         DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                               read_at            DATETIME(3) NULL,
                               email_sent_at      DATETIME(3) NULL,
                               PRIMARY KEY (id),
                               KEY ix_notifications_user (user_id, read_at, created_at),
                               CONSTRAINT fk_notifications_user    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
                               CONSTRAINT fk_notifications_workout FOREIGN KEY (related_workout_id) REFERENCES workouts(id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE TABLE backups (
                         id         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
                         created_by BIGINT UNSIGNED NOT NULL,
                         file_name  VARCHAR(255) NOT NULL,
                         size_bytes BIGINT UNSIGNED NULL,
                         status     ENUM('SUCCESS','FAILED') NOT NULL,
                         note       VARCHAR(500) NULL,
                         created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
                         PRIMARY KEY (id),
                         KEY ix_backups_created (created_at),
                         CONSTRAINT fk_backups_user FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE RESTRICT
) ENGINE=InnoDB;

-- Prvi admin nalog se ne unosi ovdje: kreira ga seed u aplikaciji
-- (lozinka se hasira u Javi), a ne ugradjenim hashem u SQL-u.