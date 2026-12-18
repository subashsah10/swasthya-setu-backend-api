CREATE TABLE IF NOT EXISTS camp_outcomes (
    id BIGSERIAL PRIMARY KEY,
    camp_id BIGINT UNIQUE NOT NULL REFERENCES health_camps(id) ON DELETE CASCADE,
    attendees INTEGER NOT NULL CHECK (attendees >= 0),
    referrals INTEGER NOT NULL DEFAULT 0 CHECK (referrals >= 0),
    services_delivered VARCHAR(500),
    notes VARCHAR(1000),
    reported_by VARCHAR(255) NOT NULL,
    reported_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
