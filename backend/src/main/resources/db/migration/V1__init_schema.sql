-- =====================================================================
-- V1__init_schema.sql
-- Core schema for OpsDesk: roles, users, categories, tickets, comments,
-- history, assets, attachments (optional).
-- Designed for PostgreSQL 16.
-- =====================================================================

CREATE TABLE roles (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(32) NOT NULL UNIQUE,
    description VARCHAR(255) NOT NULL DEFAULT ''
);

-- Lookup table; small, fixed set of values. Seeded in V2.
CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    email           VARCHAR(180) NOT NULL UNIQUE,
    password_hash   VARCHAR(120) NOT NULL,
    full_name       VARCHAR(120) NOT NULL,
    role_id         BIGINT       NOT NULL REFERENCES roles(id),
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_users_role ON users(role_id);
CREATE INDEX idx_users_active ON users(is_active);

CREATE TABLE ticket_categories (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(80)  NOT NULL UNIQUE,
    description VARCHAR(255) NOT NULL DEFAULT '',
    is_active   BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE ticket_priorities (
    id     BIGSERIAL PRIMARY KEY,
    name   VARCHAR(32) NOT NULL UNIQUE, -- LOW, MEDIUM, HIGH, URGENT
    weight INT          NOT NULL        -- numeric weight for sorting
);

CREATE TABLE ticket_statuses (
    id     BIGSERIAL PRIMARY KEY,
    name   VARCHAR(32) NOT NULL UNIQUE, -- NEW, OPEN, IN_PROGRESS, PENDING, RESOLVED, CLOSED, REOPENED
    weight INT          NOT NULL
);

CREATE TABLE assets (
    id               BIGSERIAL PRIMARY KEY,
    name             VARCHAR(120) NOT NULL,
    asset_tag        VARCHAR(64)  NOT NULL UNIQUE,
    asset_type       VARCHAR(40)  NOT NULL,           -- LAPTOP, MONITOR, PHONE, etc.
    manufacturer     VARCHAR(80),
    model            VARCHAR(80),
    status           VARCHAR(32)  NOT NULL DEFAULT 'IN_USE', -- IN_STOCK, IN_USE, RETIRED, REPAIR
    assigned_user_id BIGINT       REFERENCES users(id) ON DELETE SET NULL,
    purchase_date    DATE,
    notes            VARCHAR(500),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_assets_assigned_user ON assets(assigned_user_id);
CREATE INDEX idx_assets_status ON assets(status);

CREATE TABLE tickets (
    id                 BIGSERIAL PRIMARY KEY,
    ticket_number      VARCHAR(20)  NOT NULL UNIQUE, -- human-friendly reference, e.g. OPS-000123
    title              VARCHAR(200) NOT NULL,
    description        TEXT         NOT NULL,
    status_id          BIGINT       NOT NULL REFERENCES ticket_statuses(id),
    priority_id        BIGINT       NOT NULL REFERENCES ticket_priorities(id),
    category_id        BIGINT       NOT NULL REFERENCES ticket_categories(id),
    requester_id       BIGINT       NOT NULL REFERENCES users(id),
    assigned_to_id     BIGINT       REFERENCES users(id),
    asset_id           BIGINT       REFERENCES assets(id),
    resolution_notes   TEXT,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    resolved_at        TIMESTAMPTZ,
    closed_at          TIMESTAMPTZ
);
CREATE INDEX idx_tickets_status      ON tickets(status_id);
CREATE INDEX idx_tickets_priority    ON tickets(priority_id);
CREATE INDEX idx_tickets_category    ON tickets(category_id);
CREATE INDEX idx_tickets_requester   ON tickets(requester_id);
CREATE INDEX idx_tickets_assigned_to ON tickets(assigned_to_id);
CREATE INDEX idx_tickets_created_at  ON tickets(created_at);

CREATE TABLE ticket_comments (
    id          BIGSERIAL PRIMARY KEY,
    ticket_id   BIGINT       NOT NULL REFERENCES tickets(id) ON DELETE CASCADE,
    author_id   BIGINT       NOT NULL REFERENCES users(id),
    body        TEXT         NOT NULL,
    is_internal BOOLEAN      NOT NULL DEFAULT FALSE, -- internal notes hidden from requesters
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_ticket_comments_ticket ON ticket_comments(ticket_id);
CREATE INDEX idx_ticket_comments_author ON ticket_comments(author_id);

CREATE TABLE ticket_history (
    id          BIGSERIAL PRIMARY KEY,
    ticket_id   BIGINT       NOT NULL REFERENCES tickets(id) ON DELETE CASCADE,
    actor_id    BIGINT       REFERENCES users(id), -- nullable for system actions
    action      VARCHAR(40)  NOT NULL, -- STATUS_CHANGED, PRIORITY_CHANGED, ASSIGNED, etc.
    from_value  VARCHAR(120),
    to_value    VARCHAR(120),
    note        VARCHAR(255),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_ticket_history_ticket ON ticket_history(ticket_id);
CREATE INDEX idx_ticket_history_created ON ticket_history(created_at);

CREATE TABLE ticket_attachments (
    id           BIGSERIAL PRIMARY KEY,
    ticket_id    BIGINT       NOT NULL REFERENCES tickets(id) ON DELETE CASCADE,
    uploader_id  BIGINT       NOT NULL REFERENCES users(id),
    file_name    VARCHAR(255) NOT NULL,
    content_type VARCHAR(120) NOT NULL,
    size_bytes   BIGINT       NOT NULL,
    storage_key  VARCHAR(255) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_ticket_attachments_ticket ON ticket_attachments(ticket_id);

-- updated_at trigger
CREATE OR REPLACE FUNCTION set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_users_updated   BEFORE UPDATE ON users   FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_tickets_updated BEFORE UPDATE ON tickets FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_assets_updated  BEFORE UPDATE ON assets  FOR EACH ROW EXECUTE FUNCTION set_updated_at();
