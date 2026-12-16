# BlueStars · Hotel Information System

BlueStars is an operations system for a single hotel. Front-desk agents find available apartments, prepare quotes, book stays, check in guests, record payments, and check guests out. Check-out queues a cleaning task. An eligible worker marks it complete to return the apartment to **Ready**.

- **Reception** — availability, waitlist, itemized quotes, room and date changes, guest registration, check-in, and check-out. Agents enter booking sources and external references manually. They record payments already received, corrections, reversals, and refunds, and can issue a demo receipt PDF.
- **Operations** — a checklist of tasks available to each worker and a single action to confirm completed work.
- **Management API** — apartment and user administration, leave approvals, read-only guest and income books, audit history, and analytics.

See the [implementation checklist](IMPLEMENTATION_CHECKLIST.md) for the mobile scope, remaining reservation work, and local verification.

## Architecture

| Layer | Implementation |
| --- | --- |
| API | [Java 17 and Spring Boot](Projektovanje/backend/blueStars), with JWT authentication, server-side role checks, and REST endpoints under `/api/v1`. |
| Database | PostgreSQL 16. [Flyway migrations](Projektovanje/backend/blueStars/src/main/resources/db/migration) initialize and evolve the schema, and Hibernate validates the mappings. |
| Client | [Expo / React Native and TypeScript](Projektovanje/frontend/blueStars-mobile) for agents and operational workers. The same project has an Expo web target. The manager route is a fallback screen, and this repository has no separate manager web application. |

With the API running on port 8080, open [Swagger UI](http://127.0.0.1:8080/swagger-ui.html) or the [OpenAPI v1 JSON](http://127.0.0.1:8080/v3/api-docs/v1). Sign in through `POST /api/v1/auth/login` and use the returned token with **Authorize** in Swagger.

| Role | Typical actions |
| --- | --- |
| `AGENT` | Manage reservations and guests, record payments, check guests out, and create operational tasks. |
| `OPERATIONAL_WORKER` | View tasks matching assigned specializations and confirm completed work. |
| `MANAGER` | Manage the hotel catalog and users, decide leave requests, and view books, audit history, and analytics through the API. |

## Quick start

Use PowerShell on Windows with JDK 17, Docker Compose v2, and a PostgreSQL client (`psql.exe`). The demo launcher also accepts an existing **local** PostgreSQL instance. For the client, use Node.js 20.19.4 or later and npm. Android builds additionally require the Android SDK and an emulator or USB device.

From the repository root, start PostgreSQL and set the demo configuration in the same PowerShell session. These database credentials match the default local Compose configuration. If you override them, use matching values in Compose and the launcher.

```powershell
docker compose up -d --wait postgres

$env:POSTGRES_USER = 'efikas'
$env:POSTGRES_PASSWORD = 'efikas_local_only'
$env:BLUESTARS_JWT_SECRET = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
$env:BLUESTARS_DEMO_PASSWORD = 'BlueStars-local-demo-' + [guid]::NewGuid().ToString('N')
$env:BLUESTARS_DEMO_MANAGER_EMAIL = 'demo.manager@bluestars.local'
$env:BLUESTARS_DEMO_MANAGER_NAME = 'Demo'
$env:BLUESTARS_DEMO_MANAGER_SURNAME = 'Manager'
$env:BLUESTARS_DEMO_MANAGER_JMBG = '1000000000000'
$env:BLUESTARS_DEMO_MANAGER_ADDRESS = 'Demo Street 1'
$env:BLUESTARS_DEMO_MANAGER_PHONE = '+387 65 100 000'
$env:SERVER_ADDRESS = '127.0.0.1'

# Allow the browser origin if you plan to run the optional Expo web target.
$env:BLUESTARS_CORS_ALLOWED_ORIGINS = 'http://localhost:8082'

.\tools\local-demo\Start-LocalDemo.ps1 -PostgresHost 127.0.0.1 -SkipAdb -SkipApartmentPhotos -ReadinessTimeoutSeconds 300
```

The launcher creates or reuses the isolated `bluestars_demo` database, starts the API on port 8080, applies Flyway migrations, and seeds synthetic accounts and scenarios through the authenticated API. Expect `PASS: local demo is ready`. Open Swagger to try the backend immediately. All demo accounts use the value of `BLUESTARS_DEMO_PASSWORD`. Keep the credentials in the local shell and reuse the same demo password when restarting an existing seeded database.

The photo-free demo covers reservations, payments, receipts, and tasks. For apartment galleries and attachment testing, follow the [MinIO setup and demo tooling guide](tools/local-demo/README.md). Stop the demo backend with `.\tools\local-demo\Stop-DemoBackend.ps1 -Force`. Compose keeps database data in its named volume.

### Open the client

Run these commands in a second PowerShell session from the repository root.

```powershell
Set-Location Projektovanje/frontend/blueStars-mobile
$env:BLUESTARS_API_PROFILE = 'development'
npm ci
npm run web -- --port 8082
```

For browser testing, open `http://localhost:8082` to match the CORS origin above. The development profile targets `http://127.0.0.1:8080/api/v1`. For an Android development build, supply the Firebase `google-services.json` for your Android app ID as referenced by [app.json](Projektovanje/frontend/blueStars-mobile/app.json), run `adb reverse tcp:8080 tcp:8080` with one authorized device or emulator, and use `npm run android`.

If port 8080 is occupied, see the [alternate local port setup](IMPLEMENTATION_CHECKLIST.md#lokalni-web-pregled).

## Demo · From reservation to housekeeping

1. Sign in as `demo.agent.one@bluestars.local`. Open **Reservations** and find today's R4 booking for **C301**. Its note starts with `[DEMO:R4:`. It has a guest attached and starts at **Confirmed**.
2. Open the booking's **Check-in** action, review its guest, and confirm. The booking becomes **Checked in**. The backend adds the guest-book entry.
3. Under **Payments**, record a payment for the displayed balance. The summary becomes **Paid**. This records a payment in the ledger.
4. Confirm **Check-out** and review the early departure notice. The booking becomes **Checked out**, C301 becomes **Dirty**, and the backend creates one cleaning task for the booking.
5. Open **Demo receipt**, generate it, and open the PDF. Issuance creates one income-book entry and locks the payment ledger. Reopening serves the same stored PDF. The document is marked **DEMO – NIJE FISKALNI RAČUN** (“not a fiscal receipt”).

To demo the cleaning handoff, sign in as `demo.worker.cleaning@bluestars.local`, find the C301 cleaning task, and mark it complete to return C301 to **Ready**. R1 (A101) is a seeded example with two recorded payments, an issued PDF, and a cleaning task already in the queue.

To follow the same demo in Swagger, use `GET /api/v1/reservations` to find R4 and its ID. Under `/api/v1/reservations/{reservationId}`, the sequence is `POST /check-in`, `GET /payments/summary`, `POST /payments`, `POST /check-out`, `POST /demo-receipt`, and `GET /demo-receipt/pdf`. Swagger shows the required payload fields for each operation.

The walkthrough advances R4 and changes the seeded state. For a clean replay, use a fresh demo database as described in the [local demo guide](tools/local-demo/README.md).

## My contribution

I extended the original team project into a hotel operations system. My work includes the reservation and guest check-in flows, the payment ledger and demo receipts, and the checkout-to-housekeeping handoff. I also worked on the mobile client and the repeatable synthetic demo.

- Reservation, guest check-in, and payment implementation [reservation commit](https://github.com/savamalinovic/hotel-information-system/commit/be4d757) · [check-in commit](https://github.com/savamalinovic/hotel-information-system/commit/d3af134) · [payments commit](https://github.com/savamalinovic/hotel-information-system/commit/b10d9c8)
- Housekeeping handoff, demo receipts, and demo setup [check-out commit](https://github.com/savamalinovic/hotel-information-system/commit/dedb34d) · [receipt commit](https://github.com/savamalinovic/hotel-information-system/commit/a83d251) · [demo catalog commit](https://github.com/savamalinovic/hotel-information-system/commit/735bd40)

Original team contributions and design materials are preserved in the Git history and [project documentation](Dokumentacija). See the [development history](Dokumentacija/DEVELOPMENT_HISTORY.md) for context on the inherited schema and early API milestones.

## Developer checks

- Backend directory: `./mvnw.cmd verify`. Integration tests use the separate `efikas_test` database initialized by Compose. See [database notes](Projektovanje/database/README.md).
- Mobile directory: `npm run typecheck`, `npm run lint`, `npm run locale:check`, and `npm run config:check`.
- Demo documentation [local tools](tools/local-demo/README.md) · [seed catalogs and synthetic images](tools/demo-catalog/README.md).
