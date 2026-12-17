ALTER TABLE surveys ADD COLUMN IF NOT EXISTS schema_version INTEGER NOT NULL DEFAULT 1;
ALTER TABLE surveys ADD COLUMN IF NOT EXISTS needed_care BOOLEAN;
ALTER TABLE surveys ADD COLUMN IF NOT EXISTS care_outcome VARCHAR(20);
ALTER TABLE surveys ADD COLUMN IF NOT EXISTS travel_minutes INTEGER;
ALTER TABLE surveys ADD COLUMN IF NOT EXISTS client_submission_id VARCHAR(64);
CREATE UNIQUE INDEX IF NOT EXISTS ux_surveys_client_submission_id ON surveys (client_submission_id) WHERE client_submission_id IS NOT NULL;
CREATE TABLE IF NOT EXISTS survey_barriers (survey_id BIGINT NOT NULL REFERENCES surveys(id) ON DELETE CASCADE, barrier VARCHAR(30) NOT NULL, PRIMARY KEY (survey_id, barrier));
CREATE INDEX IF NOT EXISTS ix_surveys_locality_created ON surveys (lower(locality), created_at);
