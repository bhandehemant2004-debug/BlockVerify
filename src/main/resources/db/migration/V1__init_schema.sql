CREATE TABLE users (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  full_name     VARCHAR(100) NOT NULL,
  email         VARCHAR(150) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  role          ENUM('STUDENT','INSTITUTE','ADMIN') NOT NULL,
  enabled       BOOLEAN DEFAULT TRUE,
  created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE institutes (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id           BIGINT NOT NULL UNIQUE,
  name              VARCHAR(200) NOT NULL,
  code              VARCHAR(50) NOT NULL UNIQUE,
  wallet_address    VARCHAR(42) NOT NULL UNIQUE,
  encrypted_pk      TEXT,
  is_authorized     BOOLEAN DEFAULT FALSE,
  authorize_tx_hash VARCHAR(66),
  created_at        TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE document_requests (
  id              BIGINT AUTO_INCREMENT PRIMARY KEY,
  student_id      BIGINT NOT NULL,
  institute_id    BIGINT NOT NULL,
  credential_type ENUM('DEGREE','TENTH','TWELFTH','OTHER') NOT NULL,
  enrollment_no   VARCHAR(50),
  degree_name     VARCHAR(150),
  file_path       VARCHAR(500) NOT NULL,
  status          ENUM('PENDING','APPROVED','REJECTED') DEFAULT 'PENDING',
  reject_reason   VARCHAR(500),
  created_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  reviewed_at     TIMESTAMP NULL,
  FOREIGN KEY (student_id)   REFERENCES users(id),
  FOREIGN KEY (institute_id) REFERENCES institutes(id),
  INDEX idx_status_inst (institute_id, status)
);

CREATE TABLE credentials (
  id             BIGINT AUTO_INCREMENT PRIMARY KEY,
  credential_uid CHAR(36) NOT NULL UNIQUE,
  request_id     BIGINT NOT NULL UNIQUE,
  student_id     BIGINT NOT NULL,
  institute_id   BIGINT NOT NULL,
  student_name   VARCHAR(100) NOT NULL,
  degree_name    VARCHAR(150) NOT NULL,
  doc_hash       CHAR(64) NOT NULL UNIQUE,
  pdf_path       VARCHAR(500) NOT NULL,
  qr_path        VARCHAR(500),
  tx_hash        VARCHAR(66),
  revoke_tx_hash VARCHAR(66),
  status         ENUM('VALID','REVOKED') DEFAULT 'VALID',
  issued_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  revoked_at     TIMESTAMP NULL,
  FOREIGN KEY (request_id)   REFERENCES document_requests(id),
  FOREIGN KEY (student_id)   REFERENCES users(id),
  FOREIGN KEY (institute_id) REFERENCES institutes(id),
  INDEX idx_hash (doc_hash)
);
