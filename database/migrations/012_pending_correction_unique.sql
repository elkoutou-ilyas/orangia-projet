-- Prevent concurrent duplicate pending correction requests for one attendance row.
-- Existing duplicates are reported, never silently deleted or merged.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM demande_correction
        WHERE UPPER(statut) = 'EN_ATTENTE'
        GROUP BY id_presence
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION 'Duplicate pending correction requests exist; resolve them before applying migration 012.';
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uq_demande_correction_pending_presence
    ON demande_correction (id_presence)
    WHERE UPPER(statut) = 'EN_ATTENTE';
