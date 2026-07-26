-- 관리자 감사 로그. 관리자(role=ADMIN)가 수행한 변경 작업을 불변 기록으로 남긴다.
CREATE TABLE admin_audit_logs (
    id          UUID         PRIMARY KEY DEFAULT uuid_generate_v4(),
    admin_id    UUID         NOT NULL REFERENCES users(id),
    admin_email VARCHAR(255) NOT NULL,
    action      VARCHAR(50)  NOT NULL,
    target_type VARCHAR(30),
    target_id   UUID,
    detail      JSONB,
    ip          VARCHAR(45),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_admin_audit_logs_created_at ON admin_audit_logs(created_at DESC);
CREATE INDEX idx_admin_audit_logs_admin_id   ON admin_audit_logs(admin_id);
CREATE INDEX idx_admin_audit_logs_action     ON admin_audit_logs(action);

COMMENT ON TABLE  admin_audit_logs            IS '관리자 변경 작업 감사 로그(불변).';
COMMENT ON COLUMN admin_audit_logs.admin_email IS '수행 관리자 이메일 스냅샷(대상 삭제돼도 추적 유지).';
COMMENT ON COLUMN admin_audit_logs.detail      IS 'before/after 등 상세(JSON).';
