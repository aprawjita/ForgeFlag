# FlagForge

FlagForge is a self-hostable feature-management service. Create a flag once, then control when application code enables that feature without redeploying the application.

For example, you can release a redesigned checkout to a small percentage of users, target users by country or plan, monitor evaluations, and turn the flag off if you need to roll back.

> **Important:** a feature flag is not an authorization or security boundary. Always enforce access control in your application.

## What is included

### Backend and administration

- Java 21 and Spring Boot 3.5 modular monolith.
- PostgreSQL persistence with Flyway migrations.
- Email/password registration and login; passwords are BCrypt-hashed and management APIs use stateless JWTs.
- Organizations, memberships, roles (`OWNER`, `ADMIN`, `DEVELOPER`, `READ_ONLY`), projects, and environments.
- Environment SDK keys are returned when an environment is created and stored as hashes.
- Feature flags with enabled/archived state, default variation, rollout percentage, and optimistic version checks.
- Ordered targeting rules with `EQUALS`, `NOT_EQUALS`, `IN_LIST`, and `EXISTS` operators.
- Stable SHA-256 percentage assignment based on environment, flag, salt, and user key.
- Server-side evaluation endpoint and SDK configuration endpoint.
- Audit log records for flag creation, updates, and rule replacement.
- Redis cache-aside for SDK configuration, with PostgreSQL fallback and cache invalidation after flag changes.
- Evaluation-event ingestion with event-ID deduplication, PostgreSQL persistence, and transactional outbox.
- Scheduled outbox publication to Kafka.
- Evaluation analytics API, experiment records, and deduplicated conversion-event ingestion.
- Server-sent events (SSE) endpoint for configuration-version notifications.
- Correlation IDs, Actuator health/metrics, Prometheus scraping, and Grafana provisioning.

### SDKs and dashboard

- Java SDK in [`sdk-java/`](./sdk-java/): initial configuration load, local evaluation, periodic refresh, stale-version protection, and last-known-good configuration.
- TypeScript SDK in [`sdk-typescript/`](./sdk-typescript/): typed local evaluation, periodic refresh, retry handling, stale-version protection, and last-known-good configuration.
- React/Vite dashboard in [`dashboard/`](./dashboard/): register/login, organization selection, project/environment creation, flag creation and enable/disable, saved environments, and recent audit activity.

## Start the complete application

### Prerequisites

- Docker Desktop with the Linux container engine running.
- PowerShell on Windows (or an equivalent shell).

The containers include Java and Node runtimes, so you do not need to install them just to run the full stack.

### Run

From the project root:

```powershell
cd D:\FlagForge
docker compose up --build -d
docker compose ps
```

The first startup downloads images and builds the backend and dashboard, so it may take a few minutes. The backend waits for PostgreSQL and Redis to become healthy and runs database migrations automatically.

Open:

| Service | Address |
|---|---|
| Dashboard | <http://localhost:5173> |
| Backend health | <http://localhost:8080/actuator/health> |
| Swagger / API explorer | <http://localhost:8080/swagger-ui/index.html> |
| OpenAPI JSON | <http://localhost:8080/v3/api-docs> |
| Prometheus | <http://localhost:9091> |
| Grafana | <http://localhost:3001> |

The host ports for Redis and Kafka are `6380` and `29092`. Inside the Compose network, applications use `redis:6379` and `kafka:9092`. Host ports are remapped because those default ports may already be used by other local projects.

Check backend health:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
```

Stop the stack but keep its database volume:

```powershell
docker compose down
```

To delete the local database and start fresh, use `docker compose down -v`. **This permanently deletes FlagForge's local PostgreSQL data.**

## First use: create a flag

1. Open the dashboard and choose **Create an account**.
2. Register with your email, password, and an organization name. The new user becomes that organization's owner.
3. Use **Set up an environment** to create a project, then an environment such as `production`.
4. Copy the environment SDK key when it is displayed. The API returns the raw key only at creation time; store it somewhere secure.
5. Select or load the environment and choose **New flag**. Use a stable key such as `new-checkout`.
6. The dashboard can enable or disable a flag and display flag versions and recent audit events.
7. Integrate the SDK into your application as described below.

The dashboard currently does not provide forms for editing targeting rules, rollout percentage, experiments, or conversion events. Use Swagger or the API examples in this guide for those operations.

## How evaluation works

For an enabled, non-archived flag:

1. Targeting rules are checked in priority order. The first matching rule returns its configured variation.
2. If no rule matches and the rollout percentage is greater than zero, a stable user bucket decides whether the user receives the default variation or `"off"`.
3. If the percentage is zero, the default variation is used for everyone who did not match a rule.
4. A disabled or archived flag always returns `"off"`.

Use the same stable `userKey` for a person across requests. Changing it, the rollout salt, or the environment/flag identity can change that person's rollout assignment. A 100% rollout includes every user; a 10% rollout includes approximately one in ten.

## Use the SDKs

### TypeScript / JavaScript

The SDK package is in this repository's npm workspace. Build and test the workspace from the root:

```powershell
cd D:\FlagForge
npm ci
npm run build
npm test
```

In a consumer project, first build FlagForge, then install the local SDK package:

```powershell
npm run build --workspace @flagforge/sdk
npm install D:\FlagForge\sdk-typescript
```

Example:

```typescript
import { FlagForgeClient } from "@flagforge/sdk";

const client = await FlagForgeClient.initialize(
  process.env.FLAGFORGE_SDK_KEY!,
  { baseUrl: "http://localhost:8080" },
);

const user = {
  key: "user-1024",
  attributes: { country: "IN", plan: "pro" },
};

if (client.isEnabled("new-checkout", user)) {
  showNewCheckout();
} else {
  showExistingCheckout();
}

// Call during application shutdown to stop periodic refresh.
client.close();
```

The SDK fetches configuration at initialization and refreshes it periodically. Decisions are evaluated locally between refreshes; a refresh failure leaves the last-known-good snapshot in place. `evaluate()` returns details including the variation and reason:

```typescript
const result = client.evaluate("new-checkout", user);
console.log(result.enabled, result.value, result.reason);
```

### Java

Install the Java SDK into your local Maven repository:

```powershell
cd D:\FlagForge\sdk-java
mvn install
```

Add it to a Maven application's `pom.xml`:

```xml
<dependency>
  <groupId>com.flagforge</groupId>
  <artifactId>sdk-java</artifactId>
  <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Example:

```java
import com.flagforge.sdk.FlagForgeClient;
import com.flagforge.sdk.UserContext;
import java.util.Map;

FlagForgeClient client = FlagForgeClient.initialize(
    System.getenv("FLAGFORGE_SDK_KEY"),
    "http://localhost:8080"
);

UserContext user = new UserContext(
    "user-1024",
    Map.of("country", "IN", "plan", "pro")
);

if (client.isEnabled("new-checkout", user)) {
    showNewCheckout();
} else {
    showExistingCheckout();
}

// Call during application shutdown.
client.close();
```

Both SDKs require an environment SDK key. Do not put an administrator JWT in a client app. SDK keys are environment credentials; use appropriate controls for distributing them in browser/mobile clients.

## Manage rules and percentage rollouts

All management API calls below (except the public SDK endpoints) require the access token returned by registration or login:

```http
Authorization: Bearer <access-token>
```

You can make these calls with Swagger or `curl`. For PowerShell, `curl.exe` avoids the PowerShell `curl` alias.

### Create a flag

```http
POST /api/v1/environments/{environmentId}/flags
Content-Type: application/json

{"key":"new-checkout","name":"New checkout","description":"Redesigned checkout flow"}
```

### Set targeting rules

`PUT` replaces the complete ordered rule list. An earlier rule has higher priority.

```http
PUT /api/v1/flags/{flagId}/rules
Content-Type: application/json

[
  {
    "attribute": "country",
    "operator": "EQUALS",
    "value": "IN",
    "serveVariation": "on"
  },
  {
    "attribute": "plan",
    "operator": "IN_LIST",
    "value": "pro,business",
    "serveVariation": "on"
  }
]
```

Allowed rule attributes are `key`, `user.key`, `country`, and `plan`. `EXISTS` does not need a value; other operators compare against the string value.

### Set a gradual rollout

Patch the flag with the current `expectedVersion` (visible in the flag response). Set a default variation of `"on"` and a percentage from 0 to 100:

```http
PATCH /api/v1/flags/{flagId}
Content-Type: application/json

{"expectedVersion":1,"enabled":true,"defaultVariation":"on","percentage":10}
```

Increase the percentage as you gain confidence. To turn the feature off immediately:

```json
{"expectedVersion":2,"enabled":false}
```

If another update changed the flag version, the API responds with HTTP 409; reload the flag and retry with its new version.

## Evaluate a flag through the backend

For manual testing, first register or log in and use the returned access token:

```http
POST /api/v1/evaluate
Authorization: Bearer <access-token>
Content-Type: application/json

{
  "environmentId": "<environment-uuid>",
  "flagKey": "new-checkout",
  "userKey": "user-1024",
  "attributes": {"country":"IN","plan":"pro"}
}
```

The result includes `enabled`, `value`, `reason`, `flagVersion`, and (for a matching rule) `ruleId`. Common reasons include `RULE_MATCH`, `PERCENTAGE_ROLLOUT`, `PERCENTAGE_NOT_SELECTED`, `DEFAULT`, `FLAG_DISABLED`, and `FLAG_NOT_FOUND`.

## Events, analytics, experiments

### Record evaluation events

SDK-key-authenticated clients can batch up to 500 evaluation events:

```http
POST /api/v1/sdk/evaluation-events
X-SDK-Key: <environment-sdk-key>
Content-Type: application/json

{
  "events": [{
    "eventId": "a5b25f7b-c5ed-475d-9949-98287a51e20d",
    "flagKey": "new-checkout",
    "userKey": "user-1024",
    "variation": "on",
    "reason": "RULE_MATCH"
  }]
}
```

`eventId` is the idempotency key. Re-sending it does not create a second evaluation event. Accepted events are written to PostgreSQL and an outbox row in the same transaction; the publisher sends pending rows to Kafka.

### Query evaluation analytics

Use a management access token:

```http
GET /api/v1/environments/{environmentId}/analytics/evaluations
GET /api/v1/environments/{environmentId}/analytics/evaluations?from=2026-01-01T00:00:00Z&to=2026-01-31T23:59:59Z
Authorization: Bearer <access-token>
```

The response contains the total and counts by variation. The default time window is the most recent 30 days.

### Experiments and conversions

The API supports creating and listing experiments for a flag, starting/stopping an experiment, and recording conversion events. A conversion's `subjectKey` is hashed before storage; `eventId` prevents duplicate conversions.

```http
POST /api/v1/flags/{flagId}/experiments
Authorization: Bearer <access-token>
Content-Type: application/json

{"hypothesis":"The new checkout improves purchases","primaryMetric":"purchase"}
```

```http
POST /api/v1/experiments/{experimentId}/start
Authorization: Bearer <access-token>
```

```http
POST /api/v1/experiments/{experimentId}/conversions
Authorization: Bearer <access-token>
Content-Type: application/json

{
  "eventId": "e1db2ae6-c0c8-4c4a-9b96-71ca15bce68a",
  "subjectKey": "user-1024",
  "metricKey": "purchase",
  "value": 1
}
```

Experiment endpoints are API-only; experiment setup and reporting are not currently exposed in the dashboard.

### Configuration updates

`GET /api/v1/sdk/config` returns an environment's configuration using `X-SDK-Key`. `GET /api/v1/sdk/config/stream` exposes SSE configuration-version notifications using that same header. The included SDKs currently use periodic polling rather than subscribing to SSE.

## API reference

Use Swagger at <http://localhost:8080/swagger-ui/index.html> for request schemas and to try endpoints.

| Area | Routes |
|---|---|
| Authentication | `POST /api/v1/auth/register`, `POST /api/v1/auth/login` |
| Organizations | `GET/POST /api/v1/organizations`, `POST /api/v1/organizations/{orgId}/members` |
| Projects and environments | `POST /api/v1/projects`, `POST /api/v1/projects/{projectId}/environments` |
| Flags and rules | `GET/POST /api/v1/environments/{envId}/flags`, `PATCH /api/v1/flags/{flagId}`, `PUT /api/v1/flags/{flagId}/rules` |
| Evaluation | `POST /api/v1/evaluate` |
| SDK | `GET /api/v1/sdk/config`, `GET /api/v1/sdk/config/stream`, `POST /api/v1/sdk/evaluation-events` |
| Audit | `GET /api/v1/audit-logs?organizationId={orgId}` |
| Analytics | `GET /api/v1/environments/{environmentId}/analytics/evaluations` |
| Experiments | `POST/GET /api/v1/flags/{flagId}/experiments`, `POST /api/v1/experiments/{id}/start`, `/stop`, `/conversions` |

## Run and test components without Compose

The backend expects PostgreSQL. To run it directly, start/configure PostgreSQL, then:

```powershell
cd D:\FlagForge\backend
.\mvnw.cmd spring-boot:run
```

Build and test the backend:

```powershell
cd D:\FlagForge\backend
.\mvnw.cmd test
```

Run the dashboard dev server (the API proxy expects the backend at `localhost:8080`):

```powershell
cd D:\FlagForge
npm ci
npm run dev
```

Build/test the TypeScript SDK and dashboard:

```powershell
cd D:\FlagForge
npm run build
npm test
```

Run Java SDK tests:

```powershell
cd D:\FlagForge\sdk-java
mvn test
```

## Configuration and deployment notes

See [`.env.example`](./.env.example). Compose supplies local development values. Before deploying anywhere beyond a local machine:

- Replace all example passwords and `JWT_SECRET` with managed secrets and sufficiently random credentials.
- Use TLS, database authentication, network controls, backups, and appropriate retention.
- Review CORS, rate limiting, account lifecycle, and security settings for your deployment.
- Protect Prometheus and Grafana and configure production authentication.
- Do not expose Kafka, Redis, or management endpoints publicly without appropriate controls.
- Review experiment endpoint authorization before using experiments with untrusted tenants.

Current code is a development-ready foundation, not a security-reviewed production service. In particular, experiments are not yet tenant-authorized at the controller level, no invitation flow or password reset is included, and integration/load testing is still limited.

## Quality status

Validated locally:

- Backend: 7 tests pass.
- Java SDK: 4 tests pass.
- TypeScript SDK: 9 tests pass.
- Dashboard: 2 tests pass.
- Root TypeScript workspace build passes.
- Docker Compose configuration and image builds pass.
- Full Compose stack starts; backend health, OpenAPI, dashboard, Prometheus, and Grafana respond.
- A register → project → environment → flag → rule → evaluation smoke flow succeeds.

See [`docs/failure-modes-and-trade-offs.md`](./docs/failure-modes-and-trade-offs.md) for operational behavior and [`docs/adr/`](./docs/adr/) for architecture decisions.
