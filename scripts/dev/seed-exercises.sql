-- MySQL Workbench, zasebna lokalna konekcija. Zamijeni samo email.
USE fitness_promjena_s14;
SET @trainer_email = 'zamijeni@example.invalid';
START TRANSACTION;
SET @owner = NULL;
SELECT u.id INTO @owner FROM users u JOIN trainers t ON t.user_id=u.id
WHERE u.email=@trainer_email AND u.role='TRAINER' AND u.status='ACTIVE'
AND DATABASE()='fitness_promjena_s14' AND @trainer_email <> 'zamijeni@example.invalid'
FOR UPDATE;

-- Preskoči cijeli seed čim katalog ima bilo koji zapis, uključujući arhivu.
SET @existing = (SELECT COUNT(*) FROM exercises WHERE trainer_id=@owner);
INSERT INTO exercises (trainer_id, name, description, is_archived)
SELECT @owner, s.title, s.notes, s.archived
FROM (
    SELECT 'Čučanj' title, 'Noge • šipka' notes, 0 archived
    UNION ALL SELECT 'Iskorak', 'Noge • bučice', 0
    UNION ALL SELECT 'Bench press', 'Prsa • ravna klupa', 0
    UNION ALL SELECT 'Veslanje', 'Leđa • bučica', 0
    UNION ALL SELECT 'Potisak iznad glave', 'Ramena • bučice', 0
    UNION ALL SELECT 'Plank', NULL, 0
    UNION ALL SELECT 'Sklek (stara varijanta)', 'Test arhive', 1
) s
WHERE @owner IS NOT NULL AND DATABASE()='fitness_promjena_s14'
AND @existing=0;
SELECT @owner AS trainer_id, ROW_COUNT() AS inserted_rows;
COMMIT;
SELECT name, is_archived FROM exercises WHERE trainer_id=@owner ORDER BY is_archived, name;
