CREATE TABLE insurance_object_type (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500) NOT NULL DEFAULT '',
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE insurance_object (
    id BIGSERIAL PRIMARY KEY,
    owner_user_id BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    object_type_id BIGINT NOT NULL REFERENCES insurance_object_type(id),
    title VARCHAR(160) NOT NULL,
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX insurance_object_owner_idx ON insurance_object(owner_user_id, updated_at DESC);
CREATE INDEX insurance_object_type_idx ON insurance_object(object_type_id);

CREATE TABLE insurance_product (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    category VARCHAR(60) NOT NULL,
    object_type_id BIGINT REFERENCES insurance_object_type(id),
    description VARCHAR(1000) NOT NULL DEFAULT '',
    pricing_mode VARCHAR(20) NOT NULL CHECK (pricing_mode IN ('fixed', 'parameterized')),
    pricing_basis VARCHAR(30) NOT NULL DEFAULT 'none'
        CHECK (pricing_basis IN ('none', 'object_value', 'area', 'insured_value', 'days', 'engine_power')),
    base_price NUMERIC(12,2) NOT NULL CHECK (base_price >= 0),
    rate NUMERIC(14,8) NOT NULL DEFAULT 0 CHECK (rate >= 0),
    minimum_price NUMERIC(12,2) NOT NULL DEFAULT 0 CHECK (minimum_price >= 0),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (pricing_mode <> 'fixed' OR pricing_basis = 'none')
);
CREATE INDEX insurance_product_category_idx ON insurance_product(category, active);

CREATE TABLE policy_application (
    id BIGSERIAL PRIMARY KEY,
    client_user_id BIGINT NOT NULL REFERENCES app_user(id),
    object_id BIGINT NOT NULL REFERENCES insurance_object(id),
    product_id BIGINT NOT NULL REFERENCES insurance_product(id),
    status VARCHAR(24) NOT NULL DEFAULT 'new'
        CHECK (status IN ('new', 'in_progress', 'under_review', 'approved', 'rejected')),
    estimated_price NUMERIC(12,2) NOT NULL CHECK (estimated_price >= 0),
    client_note VARCHAR(2000) NOT NULL DEFAULT '',
    manager_comment VARCHAR(2000) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX policy_application_client_idx ON policy_application(client_user_id, created_at DESC);
CREATE INDEX policy_application_status_idx ON policy_application(status, created_at DESC);

CREATE TABLE insurance_policy (
    id BIGSERIAL PRIMARY KEY,
    policy_number VARCHAR(40) NOT NULL UNIQUE,
    application_id BIGINT NOT NULL UNIQUE REFERENCES policy_application(id),
    client_user_id BIGINT NOT NULL REFERENCES app_user(id),
    object_id BIGINT NOT NULL REFERENCES insurance_object(id),
    product_id BIGINT NOT NULL REFERENCES insurance_product(id),
    starts_on DATE NOT NULL,
    ends_on DATE NOT NULL,
    premium NUMERIC(12,2) NOT NULL CHECK (premium >= 0),
    renewal_of_policy_id BIGINT REFERENCES insurance_policy(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CHECK (ends_on >= starts_on)
);
CREATE INDEX insurance_policy_client_idx ON insurance_policy(client_user_id, ends_on DESC);
CREATE INDEX insurance_policy_dates_idx ON insurance_policy(starts_on, ends_on);

ALTER TABLE policy_application
    ADD COLUMN renewal_of_policy_id BIGINT REFERENCES insurance_policy(id);
CREATE INDEX policy_application_renewal_idx ON policy_application(renewal_of_policy_id);

CREATE TABLE insurance_claim (
    id BIGSERIAL PRIMARY KEY,
    policy_id BIGINT NOT NULL REFERENCES insurance_policy(id),
    client_user_id BIGINT NOT NULL REFERENCES app_user(id),
    description VARCHAR(4000) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'new'
        CHECK (status IN ('new', 'in_progress', 'closed')),
    payout_amount NUMERIC(12,2) CHECK (payout_amount IS NULL OR payout_amount >= 0),
    manager_comment VARCHAR(2000) NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX insurance_claim_client_idx ON insurance_claim(client_user_id, created_at DESC);
CREATE INDEX insurance_claim_policy_idx ON insurance_claim(policy_id, created_at DESC);
CREATE INDEX insurance_claim_status_idx ON insurance_claim(status, created_at DESC);

CREATE TABLE demo_seed_marker (
    marker VARCHAR(80) PRIMARY KEY,
    seeded_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
