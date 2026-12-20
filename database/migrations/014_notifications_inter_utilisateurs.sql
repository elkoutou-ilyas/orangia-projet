-- =====================================================================
-- ORANGIA — Migration 014 : Notifications inter-utilisateurs
-- PostgreSQL 14+ (idempotente)
-- =====================================================================

BEGIN;

ALTER TABLE NOTIFICATION
    ADD COLUMN IF NOT EXISTS id_expediteur BIGINT NULL;

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_notification_expediteur') THEN
        ALTER TABLE NOTIFICATION
            ADD CONSTRAINT fk_notification_expediteur
            FOREIGN KEY (id_expediteur) REFERENCES UTILISATEUR(id_utilisateur);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_notification_expediteur
    ON NOTIFICATION(id_expediteur);

COMMIT;
