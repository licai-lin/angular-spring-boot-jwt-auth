# AuthDemo deployment checklist

## PostgreSQL on Neon

- [ ] Import only the ignored `backend/.env.vercel` into the backend project's Production environment. Keep the development file `backend/.env` local. Never upload either file to Angular or commit them. Keep production credentials out of preview deployments.
- [ ] Use PORT=8080 and SPRING_PROFILES_ACTIVE=prod. Confirm JWT_ISSUER and FRONTEND_ORIGIN match the assigned backend and frontend HTTPS origins respectively. Check JWT_AUDIENCE and both Base64 signing key variables before deploying.
- [ ] Keep DB_URL on the direct Neon host because Flyway shares the URL. Preserve sslmode=verify-full, the Java default SSL factory, channelBinding=require and currentSchema=authdemo. Set DB_USERNAME and DB_PASSWORD for authdemo_runtime. Use FLYWAY_USERNAME and FLYWAY_PASSWORD for authdemo_migrator. Keep the owner login out of the deployment.
- [ ] Verify Flyway versions 1 and 1.1 and Hibernate validation. The runtime role has SELECT, INSERT and UPDATE on users and refresh_tokens. Review grants separately for any new tables. Confirm the runtime cannot create objects or change Flyway history.
- [ ] Rotate exposed credentials, verify backups and test startup after idle time. Use separate keys and databases for preview environments.

## Spring Boot container

- [ ] Confirm Docker packages `target/authdemo-backend-*.jar` and deployment logs identify the Spring service as `authdemo-backend`. Update any service-name filters in monitoring.

- [ ] Set the service root to backend. Build the Dockerfile with BuildKit. The container uses Java 21 as a non-root user and defaults to SPRING_PROFILES_ACTIVE=prod. Use PORT supplied by the host or 8080. Require HTTPS at the public edge.
- [ ] Set FRONTEND_ORIGIN to the exact public HTTPS UI origin without a path or trailing slash. This controls CORS and reset links. Set JWT_ISSUER to the stable API origin and JWT_AUDIENCE to authlab-api. Keep these values consistent across replicas.
- [ ] Generate a dedicated RSA key pair of at least 3072 bits outside the repository. Use PKCS#8 private and X.509 public PEM files. Mount them at JWT_PRIVATE_KEY_PATH and JWT_PUBLIC_KEY_PATH or configure JWT_PRIVATE_KEY_B64 and JWT_PUBLIC_KEY_B64 as secret base64 encodings of the complete PEM files. Base64 offers no secrecy. Persist keys across deploys and plan rotation. Never reuse local keys.
- [ ] For Gmail recovery set SMTP_HOST to smtp.gmail.com, SMTP_PORT to 465, SMTP_USERNAME to the full sender address, SMTP_PASSWORD to its app password and MAIL_FROM to the sender address. Production uses implicit TLS with server identity verification. Update any existing Vercel Production override of 587 to 465 before deploying this revision. A port override alone does not switch TLS modes.
- [ ] Test Forgot Password with a registered test account. The request waits for the SMTP attempt, so check that it finishes within the deployment timeout. Check backend logs for `Password recovery failed` even on HTTP 202. For authentication failures, inspect `smtpStatus` for numeric provider codes. If unavailable, keep raw replies and credentials out of logs. Unknown addresses receive the same empty response but can return faster, which may reveal account membership.
- [ ] Verify delivery, expiry, one-time use and the reset page after deployment. A blank MAIL_FROM disables link issuance in production. Keep local development on port 587 with required STARTTLS in backend/.env. The local sender defaults to SMTP_USERNAME.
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
