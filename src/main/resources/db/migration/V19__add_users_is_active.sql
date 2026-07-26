-- users에 계정 활성 여부 컬럼 추가. false면 로그인 차단(관리자 정지). 기존 행은 TRUE로 백필.
ALTER TABLE users ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE;
COMMENT ON COLUMN users.is_active IS '계정 활성 여부. false면 로그인 차단(관리자 정지).';
