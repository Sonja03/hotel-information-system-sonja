CREATE OR REPLACE FUNCTION efikas.guard_operational_task_write()
RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE
    worker_role varchar(32);
    worker_active boolean;
    reservation_apartment integer;
    specialization_code varchar(40);
    checklist_completion boolean := false;
BEGIN
    SELECT "Code" INTO specialization_code FROM efikas.specialization
    WHERE "SpecializationId" = NEW."SpecializationId";

    IF specialization_code = 'CLEANING' AND NEW."ApartmentId" IS NULL THEN
        RAISE EXCEPTION 'A cleaning task requires an apartment.' USING ERRCODE = '23514';
    END IF;
    IF NEW."Source" = 'CHECKOUT' AND specialization_code <> 'CLEANING' THEN
        RAISE EXCEPTION 'A checkout task must use the CLEANING specialization.' USING ERRCODE = '23514';
    END IF;
    IF NEW."ReservationId" IS NOT NULL AND (TG_OP = 'INSERT'
            OR NEW."ReservationId" IS DISTINCT FROM OLD."ReservationId"
            OR NEW."ApartmentId" IS DISTINCT FROM OLD."ApartmentId") THEN
        SELECT "ApartmentId" INTO reservation_apartment FROM efikas.reservation
        WHERE "ReservationId" = NEW."ReservationId";
        IF NEW."ApartmentId" IS NOT NULL AND NEW."ApartmentId" <> reservation_apartment THEN
            RAISE EXCEPTION 'Task apartment must match its reservation when linked.' USING ERRCODE = '23514';
        END IF;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        checklist_completion := OLD."Status" IN ('NEW', 'ASSIGNED', 'BLOCKED') AND NEW."Status" = 'COMPLETED';
        IF checklist_completion AND (NEW."AssignedWorkerId" IS NULL OR (
                OLD."AssignedWorkerId" IS NOT NULL AND NEW."AssignedWorkerId" <> OLD."AssignedWorkerId")) THEN
            RAISE EXCEPTION 'Checklist completion requires the assigned worker.' USING ERRCODE = '23514';
        END IF;
        IF NOT (checklist_completion
                OR (OLD."Status" = 'NEW' AND NEW."Status" IN ('ASSIGNED', 'CANCELLED'))
                OR (OLD."Status" = 'ASSIGNED' AND NEW."Status" IN ('IN_PROGRESS', 'CANCELLED'))
                OR (OLD."Status" = 'IN_PROGRESS' AND NEW."Status" IN ('BLOCKED', 'COMPLETED', 'CANCELLED'))
                OR (OLD."Status" = 'BLOCKED' AND NEW."Status" IN ('IN_PROGRESS', 'CANCELLED'))) THEN
            RAISE EXCEPTION 'Invalid task status transition.' USING ERRCODE = '23514';
        END IF;
    END IF;

    IF NEW."AssignedWorkerId" IS NOT NULL AND (TG_OP = 'INSERT' OR checklist_completion
            OR NEW."AssignedWorkerId" IS DISTINCT FROM OLD."AssignedWorkerId"
            OR (NEW."Status" = 'IN_PROGRESS' AND OLD."Status" = 'BLOCKED')) THEN
        SELECT "Role", "Active" INTO worker_role, worker_active FROM efikas.app_user
        WHERE "UserId" = NEW."AssignedWorkerId" FOR UPDATE;
        IF worker_role <> 'OPERATIONAL_WORKER' OR NOT worker_active OR NOT EXISTS (
            SELECT 1 FROM efikas.app_user_specialization assignment
            WHERE assignment."UserId" = NEW."AssignedWorkerId"
              AND assignment."SpecializationId" = NEW."SpecializationId"
        ) THEN
            RAISE EXCEPTION 'Worker is not eligible for this task.' USING ERRCODE = '23514';
        END IF;
        IF NOT checklist_completion AND (
            NOT EXISTS (SELECT 1 FROM efikas.attendance_session session
                        WHERE session."WorkerId" = NEW."AssignedWorkerId" AND session."ClockedOutAt" IS NULL)
            OR EXISTS (SELECT 1 FROM efikas.break_period pause
                       JOIN efikas.attendance_session session USING ("AttendanceSessionId")
                       WHERE session."WorkerId" = NEW."AssignedWorkerId" AND pause."EndedAt" IS NULL)
            OR EXISTS (SELECT 1 FROM efikas.availability_override override
                       WHERE override."WorkerId" = NEW."AssignedWorkerId"
                         AND override."ClearedAt" IS NULL AND override."StartsAt" <= CURRENT_TIMESTAMP
                         AND (override."EndsAt" IS NULL OR override."EndsAt" > CURRENT_TIMESTAMP))
        ) THEN
            RAISE EXCEPTION 'Worker is not eligible and available for this task.' USING ERRCODE = '23514';
        END IF;
    END IF;
    RETURN NEW;
END $$;
