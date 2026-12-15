# brightforth-auth-service

Registration, login, JWT issuing, KYC submission and review with duplicate ID detection, and sponsor applications.

Part of [Brightforth](https://github.com/peacemakerbill/brightforth). Java 21, Spring Boot 4.2.0, MongoDB.

## Run

1. Start MongoDB from the `brightforth` repo: `docker compose up -d`
2. `cp .env.example .env` and fill it in (the install script already does this)
3. `./mvnw spring-boot:run`

Health check: `http://localhost:9101/health`
