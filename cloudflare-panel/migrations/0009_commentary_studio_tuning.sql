-- Commentary Studio controller: custom rename, welcome intro, and sync tuning controls
ALTER TABLE brands ADD COLUMN commentary_studio_title TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN commentary_studio_button_label TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN commentary_studio_welcome_desc TEXT NOT NULL DEFAULT '';
ALTER TABLE brands ADD COLUMN commentary_studio_show_welcome INTEGER NOT NULL DEFAULT 1;
ALTER TABLE brands ADD COLUMN commentary_studio_auto_sync INTEGER NOT NULL DEFAULT 1;
ALTER TABLE brands ADD COLUMN commentary_studio_resync_min INTEGER NOT NULL DEFAULT 5;
ALTER TABLE brands ADD COLUMN commentary_studio_drift_ms INTEGER NOT NULL DEFAULT 400;
ALTER TABLE brands ADD COLUMN commentary_studio_step_ms INTEGER NOT NULL DEFAULT 500;
ALTER TABLE brands ADD COLUMN commentary_studio_auto_prompt INTEGER NOT NULL DEFAULT 0;
