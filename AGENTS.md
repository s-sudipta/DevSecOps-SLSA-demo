# AGENTS.md — DevSecOps PoC (Module 07: Identity, Signing & Provenance)

## 1. Project Context

- **Initiative:** Enterprise DevSecOps & SRE Implementation Proposal — **ABSLI** (PwC engagement)
- **Current Stage:** Proof of Concept (PoC) — greenfield workspace (dummy Spring Boot app + GitHub Actions CI)
- **Assigned Scope:** **Module 07 — Identity, Signing & Provenance** (Platform Architecture workstream **W2**)
- **Compliance Drivers:** IRDAI, DPDP, PCI-DSS, NIST SSDF (audit-ready traceability and zero-trust software supply chain)
- **Core Objective:** Prove mathematically that every deployed artifact:
  1. Was built by an attested, trusted runner (not an unauthorized machine)
  2. Has not been tampered with since build time (immutable digest + signature)
  3. Carries verified build provenance and SBOM metadata
  4. Has an immutable, tamper-evident record in a transparency ledger (Rekor)

## 2. Module 07 Scope & Deliverables

From the proposal deck (`Slide 9`, cross-referenced with `Slides 3, 10, 14, 15, 29`):

1. **SPIRE Deployment** — Central SPIRE Server issuing short-lived SPIFFE identities (SVIDs) to non-root ephemeral build and deploy runners via node attestation and local Workload API socket (`/opt/spire/sockets/agent.sock`). Server-to-agent communication uses `gRPC + mTLS`.
2. **Rekor Transparency Ledger** — Self-hosted central Rekor server storing tamper-evident attestation and signing events for audit and pre-deploy verification.
3. **Signing & Verification Workflow** —
   - *Build time:* Validate build runner digest → receive SPIFFE SVID → scan & generate CycloneDX SBOM → build artifact & compute SHA-256 digest → authenticate via GitHub OIDC → sign artifact & create provenance/SBOM attestations → push artifact + `.sig` + `.att` to registry → record event in Rekor.
   - *Deploy time:* Validate deploy runner digest → receive SPIFFE SVID → pull artifact by `@sha256:...` digest + `.sig` + `.att` → verify signature, provenance attestation, Builder SVID, optional SBOM attestation, and Rekor log entry → hand off evidence to Policy Server (OPA/Kyverno) to Allow/Deny deployment.
4. **Secrets & Key Management Integration** — AWS Secrets Manager for pipeline/app secrets and AWS KMS (asymmetric signing key, e.g., `ECC_NIST_P256` or `RSA_4096`) via short-lived GitHub OIDC → AWS IAM STS federation.

### Pre-Deploy Evidence Bundle (per Slide 10)
Every deployment gate expects and records:
- Deploy image/artifact digest (`@sha256:...`)
- SBOM attestation
- Provenance attestation
- Builder SVID (SPIFFE identity of the build runner)
- Build runner digest
- Rekor verification result

## 3. Target Tooling

### Explicitly Named in Proposal Slides
| Area | Tool |
|---|---|
| Workload Identity | **SPIRE** (implementing **SPIFFE** / SVID) |
| Transparency Ledger | **Rekor** (Sigstore) |
| CI & OIDC Identity | **GitHub Actions** + **GitHub OIDC provider** |
| Cloud Federation & Signing | **AWS IAM (STS)** + **AWS KMS** |
| Secret Management | **AWS Secrets Manager** |
| Artifact Storage | **AWS ECR** (containerized) and/or **AWS S3** (non-containerized) |
| Security / SBOM | **HCL AppScan** / **Snyk** (proposal mentions CycloneDX SBOM) |
| Policy Gate (adjacent Module 08) | **OPA** / **Kyverno** |
| Provenance Option (Slide 29) | **GitHub Artifact Attestations** *(see Open Decisions below)* |

### Common PoC Companion Tools (confirm before introducing)
- **Cosign** (Sigstore CLI) — signing/attaching `.sig`/`.att`, interacting with AWS KMS & Rekor, and verifying artifacts
- **Syft** — lightweight open-source CycloneDX SBOM generator if HCL AppScan/Snyk isn't available in the PoC environment

## 4. Confirmed Decisions & Remaining Open Items

Confirmed for **Phase 1 PoC** (working now with zero AWS dependency):
- [x] **Sample Application:** Dummy **Spring Boot (Maven, Java 21)** application in `app/`
- [x] **CI Orchestrator:** **GitHub Actions** (GitHub-hosted `ubuntu-latest` runners for Phase 1)
- [x] **Signing Mode (Phase 1):** **Keyless OIDC via Sigstore Cosign + Fulcio + public Rekor** (no AWS required yet; designed to swap to AWS KMS + IAM STS in Phase 2)
- [x] **Target Artifact Type (Phase 1):** **Containerized Docker image** pushed to **GHCR** (`ghcr.io/<owner>/<repo>`) by immutable `@sha256:...` digest (matches Slide 14 flow)
- [x] **SBOM Generator (Phase 1):** **Syft** (`anchore/sbom-action`) generating CycloneDX JSON

Still open for **Phase 2 (Enterprise / ABSLI target alignment)**:
- [ ] **Signing Mode (Phase 2):** Confirm AWS KMS via GitHub OIDC + self-hosted Rekor (Slides 14–15) vs. pure Sigstore keyless OIDC vs. GitHub Artifact Attestations (Slide 29)
- [ ] **Artifact Storage (Phase 2):** AWS ECR (containerized, Slide 14) and/or AWS S3 (non-containerized JAR, Slide 15)
- [ ] **PoC Hosting Environment (Phase 2):** Self-hosted VMs (Docker Compose) vs. AWS EC2 / EKS for central **SPIRE** + **Rekor**
- [ ] **Runner Setup (Phase 2):** Real GitHub Enterprise self-hosted ephemeral non-root runners attested by SPIRE
- [ ] **SPIFFE Trust Domain & Naming:** Final trust domain (placeholder: `spiffe://absli-poc.local/...`)
- [ ] **SBOM Gate Enforcement:** Slides 14–15 mark SBOM attestation validation as *optional* at deploy time — PoC currently **enforces** it (fail-closed)
- [ ] **Secrets Backend (Phase 2):** Real AWS Secrets Manager / KMS vs. local mock (e.g., LocalStack) for offline testing

## 5. Agent Guidelines

### Communication & Onboarding Style
- The user is ramping up on Module 07 from ground zero. Explain *why* a component exists and *what* it does in plain language before introducing commands, manifests, or code.
- Keep explanations structured, concise, and practical—avoid unexplained acronym dumps.
- Never invent unconfirmed environment values (AWS account IDs, ARNs, regions, GitHub org/repo names, real domains). Use clear placeholders (e.g., `<AWS_REGION>`, `<KMS_KEY_ARN>`) and document every required variable.

### Security & Architecture Rules
- **Fail closed:** Never bypass, disable, or weaken signature, provenance, SVID, or Rekor verification checks to make a demo pass.
- **No static secrets:** Never commit private keys, AWS access keys, PATs, `.env` files with real values, or hardcoded passwords. Always use `.env.example` with placeholders for required config.
- **Immutable digests only:** Always reference artifacts and base/runner images by SHA-256 digest (`@sha256:...`), never mutable tags like `:latest`, in signing and verification flows.
- **Least privilege & non-root:** Containerized runners and services must run as non-root users wherever supported, with minimal scoped IAM/SPIRE permissions.
- **Clear separation of concerns:** Keep components cleanly organized (e.g., `spire/`, `rekor/`, `signing/`, `verification/`, `policies/`, `docs/`) once implementation begins.
- **Local-safe testing:** Do not touch live AWS/GitHub/production environments without explicit user approval and confirmed target IDs.

### Verification & Documentation
- For every PoC component added, include a concise `README.md` or runbook section explaining:
  1. Purpose (what problem it solves)
  2. Prerequisites & placeholders to fill
  3. How to run & verify (including expected output and a negative test proving tampering is *blocked*)
- Track confirmed architecture decisions by updating Section 4 (Open Decisions) in this file.
