# Code conventions

Use Java 17 language features and the Maven wrapper. Java production and test
sources use Google Java Format's AOSP style (four-space indentation), pinned in
`pom.xml`. Run `./mvnw spotless:apply` before submitting changes.
`./mvnw verify` checks formatting and runs the regression suite.

- Use explicit imports, descriptive names, and braces for conditional blocks.
  Keep fields together, then constructors and methods; put private helpers after
  the public operations they support.
- Use constructor injection for production dependencies. Keep controllers focused
  on HTTP handling, services on business rules and transaction boundaries, and
  repositories on database access. Return DTOs rather than JPA entities.
- Prefer Spring Data JPA and JPQL. Use native SQL where database-specific behavior
  is required, and explain why in a short comment. Bind query parameters explicitly.
- Keep entity state changes in domain methods. Avoid generated setters and
  `equals`/`hashCode` over entity relationships. Composite identifier classes must
  implement `Serializable` and value-based equality.
- Keep receipt allocation, capacity changes, bookings, and vehicles in the same
  transaction. Preserve the window-first lock order. Receipt counters require an
  existing transaction; never allocate them in a separate transaction.
- Use the injected `Clock` for business time. Receipt financial years use
  `Asia/Kolkata`; do not substitute the parking date or the server's timezone.
- Add regression tests for behavior changes. Use real database integration tests
  for constraints, rollback, and locking, including PostgreSQL for concurrency
  changes. Formatting-only changes do not need new behavioral tests.
- Add new Liquibase changesets instead of editing applied migrations. Document
  migration compatibility and deployment requirements in the changelog.
