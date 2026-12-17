<a id="top"></a>
<p align="center">
  <img src="docs/assets/banner.svg" width="100%" alt="Brightforth Auth Service"/>
</p>

<div align="center">

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white) ![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2-6DB33F?style=for-the-badge&logo=springboot&logoColor=white) ![MongoDB 8](https://img.shields.io/badge/MongoDB-8-47A248?style=for-the-badge&logo=mongodb&logoColor=white) ![Docker ready](https://img.shields.io/badge/Docker-ready-2496ED?style=for-the-badge&logo=docker&logoColor=white)

![Port 9101](https://img.shields.io/badge/Port-9101-FF5A36?style=flat-square) ![Console built in](https://img.shields.io/badge/Console-built_in-101014?style=flat-square) ![Postman collection](https://img.shields.io/badge/Postman-collection-FF6C37?style=flat-square&logo=postman&logoColor=white) ![Auth JWT](https://img.shields.io/badge/Auth-JWT-2A2A33?style=flat-square&logo=jsonwebtokens&logoColor=white)

[Quick start](#quick-start)  ·  [Console](#console)  ·  [API reference](#api-reference)  ·  [Configuration](#configuration)  ·  [Deployment](#deployment)

</div>

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## Project structure

The code follows MVC, under `src/main/java/com/brightforth/auth/`:

| Package | What goes in it |
|---|---|
| `controllers` | HTTP endpoints. They read the request, call a service or model and return the response |
| `services` | Business logic |
| `models` | Data stored in MongoDB |
| `models/enums` | Enums |
| `repositories` | Database access |
| `config` | Spring configuration |
| `security` | Authentication, tokens and access checks |
| `exceptions` | Error types and error handling |
| `utils` | Small helpers with no state |

## API docs and tests

- Swagger UI: http://localhost:9101/swagger-ui.html (turn off with `SWAGGER_ENABLED=false`)
- Unit tests: `sh mvnw test -DskipTests=false`
- Integration tests, against a throwaway database: `BRIGHTFORTH_TEST_MONGODB_URI="mongodb://localhost:27017/brightforth_test" sh mvnw test -DskipTests=false`

## Roles

| Role | Can do, on top of what every user can |
|---|---|
| `USER` | Nothing extra |
| `SPONSOR` | A user whose sponsor application was approved. No staff powers, no forced 2FA |
| `MODERATOR` | Read and dismiss reports, take down posts |
| `COMPLIANCE` | Decide identity checks, sponsor applications and campaign approvals |
| `FINANCE` | Withdrawals, creditor payouts, milestone releases, campaign refunds |
| `ADMIN` | Everything, including user management, roles, settings and the audit log |

Roles are enforced in the `SecurityConfig` of each service. Changing a role signs the user out; a token already issued stays valid for up to 15 minutes.

## <img src="docs/assets/icons/target.svg" width="30" height="30" align="top" alt=""/> At a glance

The front door of Brightforth. It registers people, generates their usernames, signs them in, holds their private details and runs the identity verification that gates campaign creation.

|  |  |
|---|---|
| **Port** | `9101` |
| **Console** | `http://localhost:9101/console` |
| **Health** | `http://localhost:9101/health` |
| **Database** | MongoDB, database `brightforth_auth` |
| **Stack** | Java 21, Spring Boot 4.2, Spring Security, jjwt 0.12.6 |


<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/bolt.svg" width="30" height="30" align="top" alt=""/> Features

| Feature | Details |
|---|---|
| **Rich sign up** | Names, phone, country, two address lines, city, region, postal code, date of birth |
| **Generated usernames** | Built from the name plus two letters and three digits, for example `jane_wanjiru_kx482` |
| **JWT sessions** | HS256 tokens valid for 2 hours, verified locally by the other services |
| **KYC review** | National ID, passport or driving licence, approved or rejected by an admin |
| **Duplicate identity detection** | ID numbers are stored as a keyed HMAC with a unique index |
| **Brute force protection** | bcrypt at cost 12, and a 15 minute lock after 5 wrong passwords |
| **Sponsor applications** | Verified users can apply to become sponsors |


<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/route.svg" width="30" height="30" align="top" alt=""/> How it works

<img src="docs/assets/flow.svg" width="100%" alt="From sign up to verified"/>

```mermaid
stateDiagram-v2
    [*] --> NONE: register
    NONE --> PENDING: submit KYC
    PENDING --> VERIFIED: admin approves
    PENDING --> REJECTED: admin rejects
    REJECTED --> PENDING: submit again
```

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/layers.svg" width="30" height="30" align="top" alt=""/> Architecture

This service is the highlighted node.

<img src="docs/assets/platform.svg" width="100%" alt="The Brightforth platform with the Auth Service highlighted"/>

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/rocket.svg" width="30" height="30" align="top" alt=""/> Quick start

**You need:** Java 21, MongoDB on your machine running as a replica set on port 27017, and the [brightforth](https://github.com/peacemakerbill/brightforth) repository cloned next to this one. LiveKit for calls runs in Docker from that repository.

```bash
# 1. Clone
git clone git@github.com:peacemakerbill/brightforth-auth-service.git
cd brightforth-auth-service

# 2. Make sure MongoDB is running
sudo systemctl start mongod

# 3. Create your .env and fill it in
cp .env.example .env

# 4. Run
./mvnw spring-boot:run
```

To start all six services together instead:

```bash
cd ../brightforth && ./dev.sh start && ./dev.sh status
```

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/monitor.svg" width="30" height="30" align="top" alt=""/> Console

Every Brightforth service ships with its own browser console. Start the service and open **http://localhost:9101/console**. It does what the app does for this service, and shows each API request and response as it happens.

<img src="docs/assets/console.png" width="100%" alt="The Auth Service console, shown with sample data"/>

<p align="center"><sub>The auth console, shown with sample data.</sub></p>

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/sliders.svg" width="30" height="30" align="top" alt=""/> Configuration

Values are read from the environment or from a `.env` file in the project root. `.env` is git-ignored.

| Variable | Purpose |
|---|---|
| `SERVER_PORT` | HTTP port of the service |
| `MONGODB_URI` | MongoDB connection string. Must point at a replica set |
| `JWT_PRIVATE_KEY` | RSA private key that signs tokens (Base64 DER, PKCS#8). Only this service has it |
| `JWT_PUBLIC_KEY` | RSA public key that verifies tokens (Base64 DER). Identical in all six services |
| `INTERNAL_API_KEY` | Key for service to service calls, 32+ characters. Identical in all six services |
| `ALLOWED_ORIGINS` | Browser origins allowed by CORS, comma separated |
| `KYC_HASH_PEPPER` | Secret used to hash ID numbers, 32+ characters. Can be changed: old values are kept in `.kyc-keyring` |
| `KYC_HASH_PEPPER_PREVIOUS` | Older peppers, comma separated. Only needed where `.kyc-keyring` does not persist, such as containers |
| `ADMIN_EMAIL` | Email of the first admin, created on startup if no admin exists |
| `ADMIN_PASSWORD` | Password of that first admin. Only read when the admin is created |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | SMTP settings for password reset emails |
| `MAIL_LOG_CODES` | Prints reset codes in the log when `MAIL_HOST` is empty. Must be `false` in production |
| `CONSOLE_ENABLED` | Serves the browser console at `/console`. Defaults to `true`, set `false` in production |


<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/route.svg" width="30" height="30" align="top" alt=""/> API reference

| Method | Path | What it does | Access |
|---|---|---|---|
| `GET` | `/health` | Health check | Public |
| `POST` | `/api/v1/auth/register` | Register | Public |
| `POST` | `/api/v1/auth/login` | Sign in, returns a token | Public |
| `GET` | `/api/v1/auth/me` | My profile | Signed in |
| `PUT` | `/api/v1/auth/me` | Update my details | Signed in |
| `POST` | `/api/v1/kyc` | Submit KYC | Signed in |
| `POST` | `/api/v1/sponsor-applications` | Apply to be a sponsor | Signed in |
| `GET` | `/api/v1/admin/kyc` | KYC queue | Admin |
| `POST` | `/api/v1/admin/kyc/{userId}/decision` | decide KYC | Admin |
| `POST` | `/api/v1/admin/sponsors/{userId}/decision` | decide sponsor | Admin |
| `GET` | `/internal/users/{userId}` | user lookup | Internal key |

Example:

```bash
curl -X POST "http://localhost:9101/api/v1/auth/register" \
  -H "Content-Type: application/json" \
  -d '{"firstName": "Jane", "middleName": "", "lastName": "Wanjiru", "email": "jane@example.com", "phone": "254712345678", "password": "change-me-please", "country": "KE", "address1": "Kimathi Street", "address2": "", "city": "Nairobi", "region": "Nairobi", "postalCode": "00100", "dateOfBirth": "1998-07-24"}'
```

Errors come back as JSON with a readable message:

```json
{ "message": "What went wrong" }
```

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/flask.svg" width="30" height="30" align="top" alt=""/> Testing with Postman

1. Import `postman/Brightforth-Auth.postman_collection.json`
2. Set the `email` and `password` collection variables
3. Run **Login (run this first)**. The token is stored for every other request
4. Admin requests need you to log in with an admin account

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/database.svg" width="30" height="30" align="top" alt=""/> Data model

| Collection | Contents |
|---|---|
| `users` | Credentials, names, username, contact and address details, role, KYC state, sponsor state |


<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/shield.svg" width="30" height="30" align="top" alt=""/> Security

- `/internal/users/{id}` returns only id, name, role and verification state. No phone, address or date of birth.
- Name and date of birth are locked for the user once KYC is pending or verified.
- Raw ID numbers are never stored.

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/cloud.svg" width="30" height="30" align="top" alt=""/> Deployment

A `Dockerfile` is in the root and platform configs are in [`deploy/`](deploy/README.md) for Render, Fly.io, Railway and Coolify. They are starting points and have not been run against those platforms yet.

```bash
docker build -t brightforth-auth-service .
docker run --rm -p 9101:9101 --env-file .env --network host brightforth-auth-service
```

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/folder.svg" width="30" height="30" align="top" alt=""/> Project structure

```text
brightforth-auth-service
├── src/main/java/com/brightforth/auth
│   ├── config/          security, JWT filter, errors, console endpoint
│   └── ...              controllers, documents and domain logic
├── src/main/resources
│   └── application.yml
├── console/             browser console (HTML, CSS, JS)
├── postman/             Postman collection
├── deploy/              Render, Fly.io, Railway, Coolify
├── docs/assets/         images used by this README
├── Dockerfile
├── .env.example
└── pom.xml
```

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/bug.svg" width="30" height="30" align="top" alt=""/> Troubleshooting

| Symptom | What to check |
|---|---|
| Service exits on startup | `.env` exists and `JWT_PUBLIC_KEY` and `INTERNAL_API_KEY` are filled in. Read the last lines of the log |
| Cannot connect to MongoDB | `systemctl status mongod` shows it running, and `mongosh --eval "rs.status().ok"` prints `1` |
| 401 on every request | The token expired (15 minutes, clients refresh it), or `JWT_PUBLIC_KEY` differs from the auth service |
| CORS error in the browser | Your frontend origin is listed in `ALLOWED_ORIGINS` |
| Port already in use | Find the process with `lsof -i :9101`, or set `SERVER_PORT` |


<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/map.svg" width="30" height="30" align="top" alt=""/> Roadmap

Brightforth is an early version. Not built yet in this service:

- [ ] Email and phone verification
- [ ] Two-factor authentication
- [ ] Refresh tokens
- [ ] Automated face matching
- [ ] File uploads (documents are submitted as links)

<img src="docs/assets/divider.svg" width="100%" alt=""/>

## <img src="docs/assets/icons/link.svg" width="30" height="30" align="top" alt=""/> The Brightforth family

| Repository | What lives there |
|---|---|
| [brightforth](https://github.com/peacemakerbill/brightforth) | Docs, Docker Compose and the dev script |
| **brightforth-auth-service** (you are here) | Accounts, profiles, KYC |
| [brightforth-social-service](https://github.com/peacemakerbill/brightforth-social-service) | Feed, follows, reviews |
| [brightforth-messenger-service](https://github.com/peacemakerbill/brightforth-messenger-service) | Chat, calls, meetings |
| [brightforth-funding-service](https://github.com/peacemakerbill/brightforth-funding-service) | Campaigns, escrow, milestones |
| [brightforth-wallet-service](https://github.com/peacemakerbill/brightforth-wallet-service) | Ledger, M-Pesa, withdrawals |
| [brightforth-ai-service](https://github.com/peacemakerbill/brightforth-ai-service) | Coach, translation, scam check |
| [brightforth-flutter-frontend](https://github.com/peacemakerbill/brightforth-flutter-frontend) | The Flutter app |


<img src="docs/assets/divider.svg" width="100%" alt=""/>

<div align="center">

**Brightforth**: your future doesn't have to look like your past.

Built in Nairobi by [Bill Graham Peacemaker](https://github.com/peacemakerbill)

[Back to top](#top)

</div>
