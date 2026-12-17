CREATE TABLE IF NOT EXISTS surveys (
    id BIGSERIAL PRIMARY KEY,
    locality VARCHAR(255),
    problem VARCHAR(255),
    support_needed VARCHAR(255),
    severity VARCHAR(255),
    feedback VARCHAR(1000),
    timestamp VARCHAR(255),
    status VARCHAR(255),
    resolution_note VARCHAR(255),
    resolved_at TIMESTAMP(6),
    submission_ref VARCHAR(255),
    accessibility_rating VARCHAR(255),
    affordability_rating VARCHAR(255),
    transportation_rating VARCHAR(255),
    awareness_rating VARCHAR(255),
    review_status VARCHAR(255),
    demo_data BOOLEAN,
    created_at TIMESTAMP(6) WITH TIME ZONE,
    CONSTRAINT UK_surveys_submission_ref UNIQUE (submission_ref)
);

CREATE TABLE IF NOT EXISTS localities (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    demo_data BOOLEAN NOT NULL,
    active BOOLEAN NOT NULL,
    CONSTRAINT UK_localities_name UNIQUE (name)
);

CREATE TABLE IF NOT EXISTS chgs_config (
    id BIGSERIAL PRIMARY KEY,
    needs_weight INTEGER,
    accessibility_weight INTEGER,
    affordability_weight INTEGER,
    transportation_weight INTEGER,
    resource_availability_weight INTEGER,
    awareness_weight INTEGER,
    min_response_threshold INTEGER,
    updated_at TIMESTAMP(6) WITH TIME ZONE
);

CREATE TABLE IF NOT EXISTS healthcare_resources (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(255),
    category VARCHAR(255),
    locality VARCHAR(255),
    address VARCHAR(255),
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    contact_info VARCHAR(255),
    website VARCHAR(255),
    operating_hours VARCHAR(255),
    verified BOOLEAN NOT NULL,
    last_verified_date DATE,
    active BOOLEAN NOT NULL,
    demo_data BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS health_camps (
    id BIGSERIAL PRIMARY KEY,
    title VARCHAR(255),
    locality VARCHAR(255),
    organizer VARCHAR(255),
    category VARCHAR(255),
    camp_date DATE,
    time_slot VARCHAR(255),
    venue VARCHAR(255),
    description VARCHAR(255),
    active BOOLEAN NOT NULL,
    demo_data BOOLEAN NOT NULL
);

CREATE TABLE IF NOT EXISTS ngo_users (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    organization_name VARCHAR(255) NOT NULL,
    role VARCHAR(255),
    active BOOLEAN,
    CONSTRAINT UK_ngo_users_email UNIQUE (email)
);

CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGSERIAL PRIMARY KEY,
    actor_email VARCHAR(255),
    actor_role VARCHAR(255),
    action VARCHAR(255),
    target_entity VARCHAR(255),
    target_id VARCHAR(255),
    details VARCHAR(255),
    created_at TIMESTAMP(6) WITH TIME ZONE
);
