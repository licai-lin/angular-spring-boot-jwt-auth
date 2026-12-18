# AuthDemo

**[Try the live demo](https://angular-spring-boot-jwt-auth.vercel.app/login)** · [Follow a session](#follow-a-session)

Explore JWT authentication with Angular 22, Spring Boot 4.2 and PostgreSQL 17. Create a test account, inspect requests, then refresh the session and compare the old and new token IDs.

![AuthDemo login screen](docs/authdemo.png)

## Run locally

Use Java 21, Docker with Compose, OpenSSL and Node.js 22.23.1 with npm. In one terminal from the repository root, run

```sh
cd backend
./setup.sh
./mvnw spring-boot:run
```

The setup script creates an ignored .env with a random database password, generates local RSA keys and starts PostgreSQL on loopback port 55437. Keep those files private. Run the frontend in a second terminal from the repository root.

```sh
cd frontend
npm ci
npm start
```

Open [AuthDemo](http://localhost:4207), [Swagger UI](http://localhost:8087/swagger-ui/index.html) or the [health endpoint](http://localhost:8087/actuator/health). Use localhost for the UI because the API allows that exact browser origin. Stop each development server with Ctrl+C. Run `docker compose down` inside backend to stop PostgreSQL and retain the volume.

## Follow a session

1. Choose **Register**, complete the form and select **Create account**. Use a test address and a unique demo password with 8–24 characters, uppercase, lowercase and a symbol. Registration stores the email, timezone and password hash. The demo has no self-service account deletion.
2. Log in, then expand **JWT inspector** on **My profile** and check **Requests**. Registration returns 201, login returns 200 and the protected profile returns 200. The last 20 requests show only timing, method, path and status.
3. Look under **JWT claims** and find `jti`. Click **Refresh token**. The identifier changes and the previous refresh token becomes unusable. Automatic renewal starts 30 seconds before the 15-minute access token expires.
4. **Log out** revokes that refresh family. A previously issued access JWT may work until expiry. Changing or resetting the password invalidates all existing sessions on the next authenticated request. Reloading only clears the in-memory client credentials.

```text
Angular account form
├── POST /api/v1/auth/register → validate input → Argon2id → users
├── POST /api/v1/auth/login → Spring Security checks credentials
│   ├── Nimbus signs the JWT with an RSA private key
│   └── PostgreSQL stores the refresh token digest and family ID
├── GET /api/v1/users/me → bearer token → verify signature and claims
│   └── Check enabled account and password version → profile DTO
├── POST /api/v1/auth/refresh → lock account and token → rotate once
│   └── Replay revokes the family, which expires after 30 days
└── POST /api/v1/auth/logout → revoke the owned refresh family
```

Angular's route guard controls navigation. Spring Security enforces access. In Java, `@Valid` checks request DTOs before the controller runs. `@Transactional` groups database writes. Flyway applies the schema and Hibernate validates it at startup.

The [live API health endpoint](https://springauthdemoapi.vercel.app/actuator/health) returns `{"status":"UP"}` when the backend is healthy.

To check your local API, run these requests without credentials. Expect 200 and 401 respectively.

```sh
curl -i http://localhost:8087/actuator/health
curl -i http://localhost:8087/api/v1/users/me
```

## Verify and deploy

```sh
(cd backend && ./mvnw verify)
(cd frontend && npm ci && npm test -- --watch=false && npm run build)
```

The Java tests use disposable PostgreSQL containers and test keys. Angular tests cover navigation, refresh concurrency, logout and a lost refresh response.

Deploy the two directories independently using the [production checklist](full-stack-notes/production-checklist.md). SMTP delivery is optional and disabled when the sender is blank.

## Automatic deployments

[Backend CI/CD](.github/workflows/backend.yml) and [frontend CI/CD](.github/workflows/frontend.yml) run independently. Pull requests targeting main and manual runs only test and build. On a push to main, each changed app deploys once its own checks pass.

```text
Push to main
├── backend/  → Maven tests → Docker build → deploy API → check health and login CORS
├── frontend/ → Angular tests → production build → deploy UI → check login page
└── No changes under either folder → no deployment
```

Each Vercel project disables automatic Git deployments, including previews. GitHub Actions uses the Vercel CLI from the repository root. Vercel builds the tested commit with the configured project root and production settings. If both apps change, one can deploy even if the other fails. A failed post-deployment check reports an error without rolling back.

See the [deployment checklist](full-stack-notes/production-checklist.md#selective-deployments) for the four GitHub secret names. Database credentials and JWT keys stay in Vercel.
