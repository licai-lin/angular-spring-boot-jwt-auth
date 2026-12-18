# AuthDemo deployment checklist

## PostgreSQL on Neon

The ignored backend/.env keeps local Docker credentials separate from PROD_DB_URL, PROD_DB_USERNAME and PROD_DB_PASSWORD. The prod profile reads deployment environment variables. Map those three values to DB_URL, DB_USERNAME and DB_PASSWORD on the backend host only. Remove surrounding shell quotes when entering values in a secret manager. Do not upload the entire file.

- [ ] Before deployment, replace the pooled endpoint with a direct JDBC endpoint because Flyway currently shares DB_URL. Keep sslmode=verify-full and channelBinding=require. The Java SSL factory uses the JVM trust store. Use a restricted runtime role instead of the database owner.

- [ ] Create a dedicated empty database or branch. Use the direct host for migrations. Keep credentials in backend secrets only.
- [ ] Convert the Neon URL to a JDBC URL without embedded credentials. Set DB_URL to `jdbc:postgresql://<direct-host>:5432/<database>?sslmode=verify-full`. Supply DB_USERNAME and DB_PASSWORD separately. Use the actual password, decoding URL escapes if copied from a URI.
- [ ] Set FLYWAY_USERNAME and FLYWAY_PASSWORD for a separate migration owner. Give the runtime role schema usage and only required data access on users and refresh_tokens. Arrange grants with the owner before accepting traffic. Check that the runtime role cannot alter tables.
- [ ] Confirm Flyway applied 1 and 1.1, Hibernate validation passes, TLS verifies the server identity and backups can be restored. Check connection limits and first request latency after idle time.

## Spring Boot on a Docker host such as Railway

- [ ] Confirm Docker packages `target/authdemo-backend-*.jar` and deployment logs identify the Spring service as `authdemo-backend`. Update any service-name filters in monitoring.

- [ ] Set the service root to backend. Build the Dockerfile with BuildKit. The container uses Java 21 as a non-root user and defaults to SPRING_PROFILES_ACTIVE=prod. Use PORT supplied by the host or 8080. Require HTTPS at the public edge.
- [ ] Set FRONTEND_ORIGIN to the exact public HTTPS UI origin without a path or trailing slash. This controls CORS and reset links. Set JWT_ISSUER to the stable API origin and JWT_AUDIENCE to authlab-api. Keep these values consistent across replicas.
- [ ] Generate a dedicated RSA key pair of at least 3072 bits outside the repository. Use PKCS#8 private and X.509 public PEM files. Mount them at JWT_PRIVATE_KEY_PATH and JWT_PUBLIC_KEY_PATH or configure JWT_PRIVATE_KEY_B64 and JWT_PUBLIC_KEY_B64 as secret base64 encodings of the complete PEM files. Base64 offers no secrecy. Persist keys across deploys and plan rotation. Never reuse local keys.
- [ ] For email recovery set SMTP_HOST, SMTP_PORT (default 587), SMTP_USERNAME, SMTP_PASSWORD and MAIL_FROM. Use authenticated STARTTLS. With MAIL_FROM blank, the API accepts requests without issuing links. Test delivery, expiry, one-time use and the reset page before advertising recovery. Local development uses the same settings in backend/.env and defaults the sender to SMTP_USERNAME.
- [ ] Verify GET /actuator/health returns only UP, Swagger and OpenAPI return 403, and anonymous GET /api/v1/users/me returns 401. Review proxy trust and rate limits before opening registration. The current limits use the direct peer IP and process memory. A shared proxy can cause visitors to share one quota.

## Angular on Vercel

- [ ] Set root directory to frontend, build command to npm run build and output to dist/authdemo/browser. Set API_ORIGIN to the public HTTPS API origin with no trailing slash. Rebuild after changing it. Verify that the browser sends /api/v1 requests to this origin and that the login page loads leaf.svg and valley.svg. The value becomes public JavaScript. Keep all other settings on the backend.
- [ ] Test direct navigation to /login and /reset-password, registration, rotation, logout, password changes and rejected origins. Use separate environments for previews. Avoid wildcard CORS.
- [ ] Before public launch, review registration email disclosure, demo data retention, account deletion and export, abuse controls and logging. Never record passwords, Authorization headers, reset fragments, tokens or database URLs with credentials.

## Selective deployments

- [ ] Set GitHub Actions repository secrets VERCEL_TOKEN and VERCEL_ORG_ID for the Vercel team. Use a token scoped to the team with deployment access. Check its expiry.
- [ ] Match VERCEL_BACKEND_PROJECT_ID to the container project rooted at backend and VERCEL_FRONTEND_PROJECT_ID to the Angular project rooted at frontend. Each workflow maps its own ID to VERCEL_PROJECT_ID in the deploy step only. Run the Vercel CLI from the repository root.
- [ ] Keep git.deploymentEnabled false in both vercel.json files to prevent duplicate Git deployments and automatic previews. No deploy hooks or additional Actions secrets are needed. Keep application secrets in the corresponding Vercel production environment.
- [ ] On the first push to main, verify both projects build from Actions after their respective tests pass. Subsequent changes under one app should deploy only that app. Pull requests and manual runs only test and build.
- [ ] Check the production URLs in .github/scripts/check-production.sh and the public API origin in the frontend workflow after a domain change. If a post-deployment check fails, review the logs and roll back in Vercel if necessary.
