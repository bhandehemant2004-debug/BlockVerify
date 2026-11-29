# PROJECT_CONTEXT.md — BlockVerify

> **Agent instructions:** Read this file fully at the start of EVERY task. Do not deviate from the schema, flow, or rules below without asking. Work on one step at a time and wait for approval before starting the next.

---

## 1. Project Overview

**Name:** BlockVerify — Blockchain-Based Student Document Verification System
**Tagline:** "Fake Degree? Verify in 2 Seconds."

**Problem:** Companies cannot quickly verify degrees. Manual email verification with institutes takes 15–30 days, fake degrees get through, and institutes are overloaded.

**Solution:** The institute issues a credential once, signs it, and stores only the SHA-256 **hash** of the final PDF on the blockchain. Anyone can verify in seconds by scanning a QR code or uploading the PDF. No document or personal data goes on-chain.

---

## 2. Actors and Portals

| Actor | Portal | Auth | Capabilities |
|---|---|---|---|
| Admin | Admin Portal | Login | Add/remove institutes, authorize institutes on-chain, view stats |
| Institute | Institute Portal | Login | View pending requests, download docs, APPROVE / REJECT / REVOKE |
| Student | Student Portal | Login | Register, upload docs, track status, download verified PDF + QR |
| Company | Verifier Portal | **None (public)** | Scan QR or upload PDF → VALID / TAMPERED / REVOKED |

---

## 3. Tech Stack

- **Backend:** Java 17, Spring Boot 3 (Maven)
- **Database:** MySQL 8
- **Blockchain:** Polygon Amoy testnet, Solidity smart contract
- **Blockchain client:** Web3j
- **Frontend:** React (or Thymeleaf) — 3 portals + public verify page
- **Hashing:** SHA-256
- **QR:** ZXing (core + javase)
- **PDF:** Apache PDFBox
- **File storage:** local server storage (IPFS optional later)
- **Auth:** JWT + BCrypt, role-based
- **Docs:** springdoc-openapi (Swagger)

---

## 4. Package Structure

```
com.blockverify
├── config          # security, CORS, web3j, swagger, properties
├── controller      # AuthController, AdminController, InstituteController,
│                   # StudentController, VerifyController
├── service         # business logic
├── repository      # Spring Data JPA repos
├── entity          # JPA entities + enums
├── dto             # request/response objects
├── security        # JWT filter, UserDetailsService, JwtUtil
├── blockchain      # BlockchainService (interface), MockBlockchainService,
│                   # Web3jBlockchainService, generated contract wrapper
├── util            # HashService, QrService, CredentialPdfService, CryptoUtil (AES)
└── exception       # custom exceptions + GlobalExceptionHandler
```

---

## 5. Database Schema (MySQL)

```sql
CREATE DATABASE blockverify;
USE blockverify;

CREATE TABLE users (
  id            BIGINT AUTO_INCREMENT PRIMARY KEY,
  full_name     VARCHAR(100) NOT NULL,
  email         VARCHAR(150) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,           -- BCrypt
  role          ENUM('STUDENT','INSTITUTE','ADMIN') NOT NULL,
  enabled       BOOLEAN DEFAULT TRUE,
  created_at    TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE institutes (
  id                BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id           BIGINT NOT NULL UNIQUE,      -- login account of institute
  name              VARCHAR(200) NOT NULL,
  code              VARCHAR(50) NOT NULL UNIQUE,
  wallet_address    VARCHAR(42) NOT NULL UNIQUE, -- 0x...
  encrypted_pk      TEXT,                        -- AES-encrypted private key
  is_authorized     BOOLEAN DEFAULT FALSE,       -- true after on-chain authorization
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
  file_path       VARCHAR(500) NOT NULL,         -- uploaded proof documents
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
  credential_uid CHAR(36) NOT NULL UNIQUE,       -- UUID, goes inside QR
  request_id     BIGINT NOT NULL UNIQUE,
  student_id     BIGINT NOT NULL,
  institute_id   BIGINT NOT NULL,
  student_name   VARCHAR(100) NOT NULL,
  degree_name    VARCHAR(150) NOT NULL,
  doc_hash       CHAR(64) NOT NULL UNIQUE,       -- SHA-256 hex of FINAL PDF
  pdf_path       VARCHAR(500) NOT NULL,          -- final verified PDF
  qr_path        VARCHAR(500),
  tx_hash        VARCHAR(66),                    -- issue transaction
  revoke_tx_hash VARCHAR(66),
  status         ENUM('VALID','REVOKED') DEFAULT 'VALID',
  issued_at      TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  revoked_at     TIMESTAMP NULL,
  FOREIGN KEY (request_id)   REFERENCES document_requests(id),
  FOREIGN KEY (student_id)   REFERENCES users(id),
  FOREIGN KEY (institute_id) REFERENCES institutes(id),
  INDEX idx_hash (doc_hash)
);
```

**Relationships**

```
users (1) ──── (0..1) institutes         an INSTITUTE user owns one institute profile
users (1) ──── (many) document_requests  student uploads
institutes (1) ─ (many) document_requests
document_requests (1) ─ (0..1) credentials   created only on APPROVE
```

---

## 6. Smart Contract — `DocumentRegistry.sol`

Solidity ^0.8.x, deployed on Polygon Amoy.

```
owner                                  // deployer (admin wallet)
mapping(address => bool) authorized    // authorized institutes
struct Credential { address issuer; uint256 issuedAt; bool revoked; bool exists; }
mapping(bytes32 => Credential) credentials
```

| Function | Access | Behavior |
|---|---|---|
| `authorizeInstitute(address)` | owner only | marks address authorized |
| `removeInstitute(address)` | owner only | removes authorization |
| `issueCredential(bytes32 hash)` | authorized institutes | stores issuer + timestamp; reverts if hash already exists |
| `revokeCredential(bytes32 hash)` | original issuer only | sets revoked = true |
| `verifyCredential(bytes32 hash) view` | public | returns `(exists, revoked, issuer, issuedAt)` |

Emit events: `InstituteAuthorized`, `InstituteRemoved`, `CredentialIssued`, `CredentialRevoked`.

**Privacy rule:** only the hash, issuer address, timestamp, and revoked flag go on-chain. Never names, marks, Aadhaar, or any personal data.

---

## 7. REST API Map

**Public**
- `POST /api/auth/register` — students only
- `POST /api/auth/login`
- `GET  /api/verify/uid/{uid}` — verify by QR uid
- `POST /api/verify/upload` — multipart PDF; returns VALID / TAMPERED / REVOKED

**Admin** (`ROLE_ADMIN`) — `/api/admin/**`
- create institute (user + institute row + generated wallet)
- list institutes, remove institute
- authorize institute (on-chain)
- stats (total issued, valid, revoked)

**Institute** (`ROLE_INSTITUTE`) — `/api/institute/**`
- list PENDING requests (own institute only)
- download request documents
- `POST /requests/{id}/approve`
- `POST /requests/{id}/reject` (reason required)
- `POST /credentials/{id}/revoke`

**Student** (`ROLE_STUDENT`) — `/api/student/**`
- list authorized institutes
- `POST /requests` (multipart) and `GET /requests`
- `GET /credentials`, download PDF, download QR

---

## 8. Core Flow (END-TO-END)

1. **Student uploads** documents and picks an institute → request `PENDING`.
2. **Institute reviews** the documents and clicks APPROVE (or REJECT with a reason).
3. **On APPROVE, in this exact order:**
   1. Generate `credential_uid` (UUID).
   2. Build QR encoding `https://<host>/verify?uid=<credential_uid>`.
   3. Generate the credential PDF with the QR **embedded**.
   4. Compute SHA-256 of the **final PDF bytes**.
   5. Call `issueCredential(hash)` signed by the institute's wallet.
   6. Wait for the transaction receipt.
   7. Save the `credentials` row, set request to `APPROVED`.
4. **Student** downloads verified PDF + QR.
5. **Company** scans the QR or uploads the PDF on the public portal:
   - hash found, not revoked → ✅ **VALID**
   - hash not found → ❌ **TAMPERED**
   - hash found, revoked → ⚠️ **REVOKED**
   - Result shows student name, degree, institute, issue date (read from DB).

---

## 9. Critical Rules (DO NOT VIOLATE)

1. **Hash order:** QR must be embedded in the PDF BEFORE hashing. Hashing first and stamping the QR afterward changes the hash and breaks verification.
2. **Atomicity:** if the blockchain call fails, no `credentials` row may exist and the request stays `PENDING`. No DB record without a chain record.
3. **Ownership:** an institute may only see and act on its own requests and credentials. A student may only see their own data. Enforce in the service layer, not just the controller.
4. **Keys:** institute private keys are AES-encrypted with a master key from an environment variable, decrypted only in memory at signing time, never logged, never returned in any API response.
5. **Secrets:** no secrets in code or git. Use environment variables and `.env` (gitignored).
6. **Uploads:** validate type (PDF/JPG/PNG) and size; store with UUID-based sanitized filenames; never trust the original filename (path traversal).
7. **Public endpoints:** rate-limited, and they never expose internal IDs, file paths, or private data.
8. **Schema:** `spring.jpa.hibernate.ddl-auto=validate`. Schema changes go through SQL scripts or Flyway migrations only.
9. **Blockchain behind an interface:** all chain calls go through `BlockchainService`. `MockBlockchainService` is used for dev and tests, `Web3jBlockchainService` for the real chain, switched by Spring profile.
10. **Passwords:** BCrypt only. Never store or log plaintext.

---

## 10. Configuration (environment variables)

```
DB_URL=jdbc:mysql://localhost:3306/blockverify
DB_USERNAME=
DB_PASSWORD=
JWT_SECRET=
JWT_EXPIRY_MINUTES=60
AES_MASTER_KEY=              # 32 bytes, base64
BLOCKCHAIN_RPC_URL=          # Polygon Amoy RPC
CONTRACT_ADDRESS=
OWNER_PRIVATE_KEY=           # admin/deployer wallet (used for authorizeInstitute)
UPLOAD_DIR=./uploads
APP_BASE_URL=http://localhost:8080
SPRING_PROFILES_ACTIVE=dev   # dev = mock chain, prod = real chain
```

---

## 11. Verification Result Contract (public API response)

```json
{
  "status": "VALID | TAMPERED | REVOKED",
  "studentName": "Ramesh Kumar",
  "degreeName": "B.Tech Computer Science",
  "instituteName": "Nagpur University",
  "issuedAt": "2026-11-20T10:15:00Z",
  "txHash": "0x..."
}
```

For `TAMPERED`, only `status` and a message are returned (no personal data, since the hash matched nothing).

---

## 12. Build Order and Progress

Mark each step done only after it is tested.

- [x] **Step 0:** `PROJECT_CONTEXT.md` added to repo
- [x] **Step 1:** Project skeleton and dependencies
- [x] **Step 2:** Entities and repositories
- [x] **Step 3:** JWT authentication and roles
- [x] **Step 4:** Admin module (with `MockBlockchainService`)
- [x] **Step 5:** Student upload flow
- [x] **Step 6:** Institute review flow (reject + ownership checks)
- [x] **Step 7:** Core engine: PDF, QR, SHA-256 hash (+ unit tests)
- [x] **Step 8:** Real blockchain integration (Web3j)
- [x] **Step 9:** Approve and revoke (transactional)
- [x] **Step 10:** Student wallet and public verifier
- [x] **Step 11:** Frontend (3 portals + verify page)
- [x] **Step 12:** Integration tests, CORS, Swagger, Docker

---

## 13. Coding Conventions

- Controllers are thin; business logic lives in services.
- Use DTOs for all request/response bodies; never expose entities directly.
- Use Bean Validation (`@Valid`) on all inputs.
- Use constructor injection (Lombok `@RequiredArgsConstructor`).
- Throw custom exceptions; handle them in `GlobalExceptionHandler`, returning `{timestamp, status, error, message, path}`.
- Use `@Transactional` on state-changing service methods.
- Write unit tests for utilities (hash, QR, crypto) and integration tests for each flow.

---

## 14. Demo Script (for Viva)

1. Admin creates and authorizes an institute.
2. Student registers and uploads documents.
3. Institute approves → student gets PDF + QR.
4. Verify via QR → ✅ **VALID**.
5. Edit one digit in the PDF, upload → ❌ **TAMPERED**.
6. Institute revokes the credential, verify again → ⚠️ **REVOKED**.

---

## 15. Future Scope (do NOT implement now)

- Aadhaar / DigiLocker integration
- Zero-Knowledge Proofs ("I passed" without showing marks)
- Experience letters, internship and skill certificates
- Government jobs, visa verification, admissions
- Browser-wallet (MetaMask) signing or HSM/KMS key management in production
