ALTER TABLE surveys ADD COLUMN IF NOT EXISTS travel_time_band VARCHAR(20);
ALTER TABLE surveys ADD COLUMN IF NOT EXISTS support_preference VARCHAR(30);
ALTER TABLE surveys ADD COLUMN IF NOT EXISTS knows_free_services VARCHAR(10);

CREATE TABLE IF NOT EXISTS survey_nearby_facilities (
    survey_id BIGINT NOT NULL REFERENCES surveys(id) ON DELETE CASCADE,
    facility_type VARCHAR(30) NOT NULL,
    PRIMARY KEY (survey_id, facility_type)
);
