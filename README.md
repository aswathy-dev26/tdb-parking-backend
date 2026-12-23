# tdb-parking-backend

Spring Boot backend for pilgrim vehicle parking at the Travancore Devaswom Board.
This initial setup provides the application and database configuration. Concurrent
bookings, safe retries, cancellations and financial year-based receipts are planned.

## Initial commit

- Added the Spring Boot 3.5.16 application, Java 21 compiler settings and Maven wrapper.
- Configured PostgreSQL and Hibernate schema validation in [application.yaml](src/main/resources/application.yaml).
- Added a Spring Boot application context test and Actuator health checks.
- Added [CHANGELOG.md](CHANGELOG.md) and recorded `build.version=1.0.0` in [version.properties](version.properties). Maven still uses `0.0.1-SNAPSHOT` as the artifact version.

[The master changelog](src/main/resources/db/changelog/changelog-master.xml) lists 32 SQL files.
To run migrations, add the referenced SQL files under `src/main/resources/db/changelog/`
and the Liquibase dependency in `pom.xml`.

## Run locally

Use JDK 21 and a running PostgreSQL instance. Ensure the database exists and the
user can connect to it. Set all three variables in your environment or add them
to the Git-ignored `parking-local.properties` file in the project root. Replace
the password placeholder with your local password.

```properties
POSTGRES_URL=jdbc:postgresql://localhost:5432/tdb_parking_db
POSTGRES_USER=tdb_parking_user
POSTGRES_PASSWORD=<your-database-password>
```

Run the tests and start the application from the project root.

```sh
./mvnw test
./mvnw spring-boot:run
```

Check [application health](http://localhost:8080/actuator/health) once the server starts.
