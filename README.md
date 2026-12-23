# DevSecOps PoC — Module 07: Identity, Signing & Provenance

Working **Phase 1 Proof of Concept** for the ABSLI Enterprise DevSecOps & SRE proposal (**Module 07**).

It uses a dummy **Spring Boot** container app and **GitHub Actions** to demonstrate the full supply-chain trust loop **without needing AWS access yet**:

1. Build & test the Spring Boot app (`app/`) and package it as a **non-root Docker image**.
2. Push the image to **GitHub Container Registry (GHCR)** and lock its immutable **`@sha256:...` digest**.
3. Generate a **CycloneDX SBOM** (`Syft`) and **SLSA Provenance v1** metadata.
4. Use **GitHub OIDC** + **Sigstore Cosign (keyless via Fulcio)** to:
   - Sign the exact image digest
   - Attach the SBOM attestation
   - Attach the Provenance attestation
   - Record every signing/attestation event in the **Rekor** tamper-proof transparency ledger
5. Run a **fail-closed Pre-Deploy Verification Gate** (`cd-verify-gate.yml`) that rejects mutable tags, verifies the signature + Rekor entry + provenance + SBOM, and produces the **Pre-Deploy Evidence Bundle** JSON matching Proposal Slide 10.

> See [docs/phase2-spire-kms-rekor.md](docs/phase2-spire-kms-rekor.md) for how this maps cleanly onto **self-hosted SPIRE/SPIFFE, self-hosted Rekor, AWS KMS, AWS Secrets Manager, and AWS ECR**.

---

## Project Layout

```text
.
├── AGENTS.md                           # Project context, confirmed decisions & security rules
├── README.md                           # This runbook
├── app/                                # Dummy Spring Boot app (Maven, Java 21, non-root Dockerfile)
├── .github/workflows/
│   ├── ci-sign-attest.yml              # Build -> SBOM -> Sign -> Attest -> Rekor -> calls Verify Gate
│   └── cd-verify-gate.yml              # Standalone Pre-Deploy Verify Gate (fail-closed)
└── docs/
    └── phase2-spire-kms-rekor.md       # Honest Phase 1 -> Phase 2 enterprise mapping
```

---

## Prerequisites & Placeholders

No secrets or AWS accounts are required for Phase 1. You only need:
- A **GitHub repository** (public or private) where you can push code and run GitHub Actions.
- **GitHub Actions package permissions enabled:**
  - Go to your repo → **Settings → Actions → General → Workflow permissions**
  - Select **Read and write permissions** (so `GITHUB_TOKEN` can push to GHCR).
- *(Optional, for local unit tests only)*: Java 21+ and Maven 3.9+.

---

## How to Run & Verify (Positive Test)

1. Push this repository to GitHub on branch `main`:
   ```bash
   git init
   git add .
   git commit -m "feat: initial Module 07 Spring Boot PoC with Cosign keyless OIDC and Rekor"
   git branch -M main
   git remote add origin https://github.com/<YOUR_ORG_OR_USER>/<YOUR_REPO>.git
   git push -u origin main
   ```
2. Open the **Actions** tab on GitHub and click the running **CI - Build, SBOM, Sign & Attest (Module 07)** workflow.
3. Wait for both jobs to turn green:
   - **Build, Scan SBOM, Sign & Record in Rekor**
   - **Simulate Pre-Deploy Verification Gate**
4. Expected outputs:
   - Job summary shows the immutable `ghcr.io/<owner>/<repo>@sha256:...` digest and **Pre-Deploy Verification Gate — ALLOW ✅**.
   - Downloadable workflow artifacts:
     - `module07-build-evidence-<sha>` → `build-digest.txt`, `sbom-cyclonedx.json`, `provenance.json`
     - `module07-pre-deploy-evidence-<run_id>` → `evidence-bundle.json`, `sig-verify.json`, `provenance-verify.json`, `sbom-verify.json`

---

## Negative Tests (Proving Tampering & Unverified Inputs Are Blocked ❌)

Run **Actions → CD - Pre-Deploy Verify Gate (Module 07) → Run workflow** to demonstrate fail-closed blocking during your demo:

1. **Mutable tag rejection test**
   - Set `image_ref` = `ghcr.io/<your-owner>/<your-repo>:latest`
   - Expected result: **FAIL ❌** with `DENIED — Artifact must be referenced by immutable @sha256:<64-hex> digest.`
2. **Wrong signer identity test (spoofed pipeline test)**
   - Set `image_ref` = your real `ghcr.io/<your-owner>/<your-repo>@sha256:...` from `build-digest.txt`
   - Set `expected_identity` = `https://github.com/evil-org/evil-repo/.github/workflows/fake.yml@refs/heads/main`
   - Expected result: **FAIL ❌** — Cosign rejects the image because the OIDC identity in the Fulcio certificate does not match.
3. **Unsigned image test**
   - Set `image_ref` = any valid public image digest you did **not** sign (or a fake digest)
   - Expected result: **FAIL ❌** — no valid signature/Rekor entry found.

---

## Local App Verification (No Docker Needed)

```powershell
mvn -B -f app/pom.xml test
```
Expected result: `BUILD SUCCESS` with 2 passing unit tests (`HealthControllerTest`).
