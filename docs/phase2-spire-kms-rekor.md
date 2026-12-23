# Phase 1 → Phase 2 Roadmap (Full ABSLI Module 07 Alignment)

This document explains honestly **what Phase 1 proves today** versus **what Phase 2 adds** once AWS, GitHub Enterprise, and self-hosted runner infrastructure are provisioned by the team.

## Side-by-Side Comparison

| Capability (Proposal Slide 9 / 10 / 14) | Phase 1 PoC (This Repo Today) | Phase 2 Target (Enterprise / Full ABSLI) |
|---|---|---|
| **Sample App** | Dummy Spring Boot (Maven, Java 21), non-root container | ABSLI archetype app (Core/Digital/etc.) |
| **CI Orchestrator** | GitHub Actions (`ubuntu-latest`) | GitHub Enterprise + self-hosted hardened ephemeral non-root runners |
| **Workload Identity** | GitHub Actions **OIDC JWT** (identifies repo + workflow + branch) | **SPIRE Server + Agent** (`gRPC + mTLS`, node attestation) issuing short-lived **SPIFFE SVIDs** via `/opt/spire/sockets/agent.sock` |
| **Artifact Registry** | **GHCR** (`ghcr.io/<owner>/<repo>@sha256:...`) | **AWS ECR** (containerized, Slide 14) and/or **AWS S3** (non-containerized, Slide 15) |
| **Signing Key & Auth** | **Sigstore Fulcio** keyless ephemeral cert via GitHub OIDC | Confirm: **AWS KMS (`ECC_NIST_P256` / `RSA_4096`)** via GitHub OIDC → AWS IAM STS (Slides 14–15) vs. Fulcio vs. GitHub Artifact Attestations (Slide 29) |
| **Transparency Ledger** | **Sigstore Public Rekor** | **Self-hosted Central Rekor Server** (with private audit DB & network controls) |
| **SBOM Format** | **CycloneDX JSON** via Syft (`anchore/sbom-action`) | **CycloneDX JSON** via HCL AppScan / Snyk (plus DefectDojo upload) |
| **Provenance** | **SLSA Provenance v1** attestation via Cosign | Signed provenance embedding **Builder SVID** + **Build runner digest** |
| **Pre-Deploy Gate** | `cd-verify-gate.yml` (fail-closed Cosign verify + JSON evidence bundle) | Deploy VM runner + **OPA / Kyverno** Policy Server (Module 08) + ArgoCD GitOps sync |
| **Secrets Management** | Built-in `GITHUB_TOKEN` only (zero static secrets) | **AWS Secrets Manager** for pipeline/app secrets + **AWS KMS** for signing keys |

## How Phase 2 Plugs Into These Exact Workflows

1. **Swap GitHub-hosted runner → Self-hosted SPIRE-attested runner**
   - Change `runs-on: ubuntu-latest` to your self-hosted ephemeral runner labels.
   - Mount `/opt/spire/sockets/agent.sock` into the non-root runner container so the pipeline fetches its short-lived **X.509/JWT SVID** before building/signing.
   - Include the actual `builderSvid` and `buildRunnerDigest` in `provenance.json` and `evidence-bundle.json`.

2. **Swap Public Rekor → Self-hosted Rekor**
   - Pass `--rekor-url https://<your-rekor-host>` (and `--trusted-root <path-to-trusted-root.json>`) to `cosign sign`, `cosign attest`, `cosign verify`, and `cosign verify-attestation`.

3. **Swap Keyless Fulcio → AWS KMS (if PwC confirms Slides 14–15)**
   - Add `aws-actions/configure-aws-credentials` using `role-to-assume: <AWS_IAM_ROLE_ARN>` (no static access keys!).
   - Replace `cosign sign --yes "$IMAGE_REF"` with `cosign sign --yes --key "awskms:///<KMS_KEY_ARN>" "$IMAGE_REF"`.
   - Replace `--certificate-oidc-issuer` / `--certificate-identity` on verify with `--key "awskms:///<KMS_KEY_ARN>"` (plus IAM read-only `kms:GetPublicKey` or exported public key).

4. **Swap GHCR → AWS ECR**
   - Change `REGISTRY` to `<AWS_ACCOUNT_ID>.dkr.ecr.<AWS_REGION>.amazonaws.com` and log in via `aws-actions/amazon-ecr-login`.

5. **Connect Policy Server (Module 08)**
   - Feed `module07-pre-deploy-evidence-<run_id>/evidence-bundle.json` directly into **OPA** or **Kyverno** to enforce Allow/Deny before ArgoCD sync.
