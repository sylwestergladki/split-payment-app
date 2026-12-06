# Split Payment API

A REST API for managing shared expenses, calculating group balances, suggesting settlements, and recording financial transfers between group members.

Built with **Java 25**, **Spring Boot 4**, **Domain-Driven Design (DDD)**, and **Clean Architecture** principles.

The application follows a **Modular Monolith** architecture, with a strong focus on domain modeling, financial consistency, transaction management, security, and automated testing.

## Project Status

**Full-stack MVP — under active development.**

The core expense-sharing workflow is implemented, including a React-based web frontend, Keycloak authentication, settlement suggestions, and AI-powered expense parsing.

Current development focuses on backend reliability, concurrency control, transaction consistency, and cloud deployment.

## Features

### Identity and Authentication

- Keycloak-based authentication.
- OAuth 2.0 Resource Server with JWT validation.
- Mapping external Keycloak identities to internal application users.
- User profile synchronization.
- Authenticated user profile retrieval.

### Group Management

- Create expense-sharing groups.
- Retrieve groups belonging to the authenticated user.
- View group details.
- Add members to existing groups.
- Membership-based authorization.

### Expense Management

- Create, retrieve, update, and delete expenses.
- Equal expense splitting among selected participants.
- Support for different payers and participants.
- Group membership validation.
- Precise monetary calculations using `BigDecimal`.

### Balance Calculation

- Calculate individual member balances.
- Include both expenses and recorded settlements.
- Track outstanding debts and receivables.
- Maintain zero-sum financial balances within each group.

### Settlement Management

- Generate settlement suggestions based on outstanding balances.
- Record full and partial settlements.
- Retrieve settlement history.
- Prevent settlement overpayments.
- Validate sender and recipient balances.
- Ensure that only the authenticated sender can record a settlement.

### AI-Powered Expense Parsing

- Convert natural language descriptions into structured expense data.
- Resolve group members from expense descriptions.
- Use group-specific context during expense parsing.
- Integrate OpenAI models through Spring AI.

Example input:

> Anna paid 120 PLN for dinner with John and Mark.

The AI module interprets the description and prepares structured expense data for the expense creation workflow.

### Concurrency and Transaction Management

- Pessimistic group-level locking.
- Transactional financial operations.
- Protection against concurrent settlement overpayments.
- Shared locking protocol for expense and settlement modifications.
- Explicit transaction propagation requirements.
- Database-level concurrency integration tests.

## How Balances Work

A positive balance indicates that a member should receive money.

A negative balance indicates that a member owes money.

For example, Anna pays 100.00 for herself and John.

| Member | Initial balance |
| --- | ---: |
| Anna | +50.00 |
| John | -50.00 |

John records a settlement of 30.00 to Anna.

| Member | Updated balance |
| --- | ---: |
| Anna | +20.00 |
| John | -20.00 |

The sum of all member balances remains zero.

### Settlement Rules

A settlement must satisfy the following business rules:

- Both participants must belong to the same group.
- The authenticated user must be the sender.
- The sender and recipient must be different users.
- The settlement amount must be positive.
- The sender must have an outstanding debt.
- The recipient must have an outstanding receivable.
- The settlement amount cannot exceed the sender's outstanding debt.
- The settlement amount cannot exceed the recipient's outstanding receivable.

The maximum allowed settlement amount is the smaller of the sender's outstanding debt and the recipient's outstanding receivable.

Partial settlements are supported.

Settlement suggestions are recommendations rather than mandatory payment instructions. Any settlement satisfying the business rules is allowed.

A recorded settlement represents a user-declared financial transfer. The application does not process payments or independently verify banking transactions.

## Tech Stack

### Backend

| Area | Technology |
| --- | --- |
| Language | Java 25 |
| Framework | Spring Boot 4 |
| Architecture | Modular Monolith, DDD, Clean Architecture |
| Security | Spring Security |
| Authentication | Keycloak, OAuth 2.0, JWT |
| Persistence | Spring Data JPA, Hibernate |
| Database | PostgreSQL 17 |
| Database migrations | Flyway |
| Transaction management | Spring Transactions |
| Concurrency control | Pessimistic Locking |
| AI integration | Spring AI, OpenAI |
| Build system | Gradle Kotlin DSL |
| Unit testing | JUnit 5, Mockito, AssertJ |
| Integration testing | Spring Boot Test, Testcontainers |
| Architecture testing | ArchUnit |
| API testing | Bruno |

### Frontend

| Area | Technology |
| --- | --- |
| Language | TypeScript |
| Framework | React |
| Build tool | Vite |
| Styling | Tailwind CSS |
| UI components | shadcn/ui |
| Authentication | Keycloak JS |
| Internationalization | i18next |
| Supported languages | English, Polish |

The frontend is maintained separately from the backend API.

## Architecture

### Modular Monolith

The application is organized around business capabilities rather than technical responsibilities.

Each business module owns its application logic, domain models, and infrastructure implementation where applicable.

```text
src/main/java/pl/sylwestergladki/split_payment_api/
├── ai/
│   ├── api/
│   ├── application/
│   └── infrastructure/
├── expenses/
│   ├── api/
│   ├── application/
│   ├── domain/
│   └── infrastructure/
├── groups/
│   ├── api/
│   ├── application/
│   ├── domain/
│   └── infrastructure/
├── identity/
│   ├── api/
│   ├── application/
│   ├── domain/
│   └── infrastructure/
├── settlements/
│   ├── api/
│   ├── application/
│   ├── domain/
│   └── infrastructure/
├── security/
├── shared/
└── SplitPaymentApiApplication.java
```

### Business Modules

| Module | Responsibility |
| --- | --- |
| `identity` | Application users and external identity mapping |
| `groups` | Groups and membership management |
| `expenses` | Expense lifecycle and expense splitting |
| `settlements` | Balance calculation, settlement suggestions, and financial settlements |
| `ai` | Natural language expense parsing and resolution |
| `security` | Authentication and security configuration |
| `shared` | Shared value objects and cross-cutting components |

### Architectural Layers

**API Layer**

- REST controllers.
- Request and response DTOs.
- Input validation.
- HTTP exception handling.

**Application Layer**

- Business use cases.
- Operation orchestration.
- Authorization checks.
- Transaction boundaries.

**Domain Layer**

- Domain entities and aggregates.
- Value objects.
- Business invariants.
- Repository interfaces.
- Domain services.
- Domain exceptions.

**Infrastructure Layer**

- JPA entities.
- Spring Data repositories.
- Persistence adapters.
- External service integrations.
- Framework-specific implementations.

### Dependency Direction

```mermaid
flowchart TD
    API[API Layer] --> Application[Application Layer]
    Application --> Domain[Domain Layer]
    Infrastructure[Infrastructure Layer] --> Domain
    Infrastructure --> Application
```

The domain layer remains independent of Spring, JPA, HTTP, and infrastructure-specific implementation details.

Persistence is accessed through repository abstractions defined in the domain layer.

### Domain Services

The settlements module contains dedicated domain services responsible for financial calculations and validation.

| Domain service | Responsibility |
| --- | --- |
| `GroupBalanceCalculator` | Calculate member balances from expenses and settlements |
| `SettlementSuggestionCalculator` | Generate settlement suggestions |
| `SettlementValidator` | Enforce settlement-related financial invariants |

## Concurrency Control

Financial operations must remain consistent even when multiple requests are processed concurrently.

Consider a scenario where John owes Anna 100.00 and two concurrent requests attempt to settle the entire debt.

Without proper concurrency control, both requests could read the same initial balance and independently record a settlement, resulting in an overpayment.

The application uses pessimistic locking to serialize conflicting financial operations within the same group.

### Pessimistic Locking Strategy

The group database row acts as the synchronization point for financial modifications.

The following operations acquire a pessimistic write lock:

- Creating an expense.
- Updating an expense.
- Deleting an expense.
- Recording a settlement.

The lock remains active until the enclosing database transaction commits or rolls back.

```mermaid
sequenceDiagram
    participant T1 as Transaction 1
    participant DB as PostgreSQL
    participant T2 as Transaction 2

    T1->>DB: Acquire group lock
    DB-->>T1: Lock acquired
    T1->>DB: Calculate balances
    T2->>DB: Attempt to acquire group lock
    Note over T2,DB: Waiting for lock
    T1->>DB: Save settlement
    T1->>DB: Commit
    DB-->>T2: Lock acquired
    T2->>DB: Recalculate balances
    DB-->>T2: Updated balances
    Note over T2: Settlement validation fails
    T2->>DB: Rollback
```

This strategy allows financial operations in different groups to execute independently while protecting conflicting operations within the same group.

All participating financial write operations must follow the same locking protocol.

### Transaction Management

The application uses Spring's declarative transaction management to define business operation boundaries.

Key concepts include:

- Atomic financial operations.
- Transaction propagation.
- Automatic rollback for unchecked exceptions.
- Read-only transactions for query operations.
- Mandatory transaction participation for pessimistic lock acquisition.
- Transaction-scoped database locks.

The locking strategy relies on PostgreSQL's `READ COMMITTED` isolation level.

### Financial Invariants

The application enforces the following financial invariants:

- Monetary calculations use decimal arithmetic.
- Expense splits must match the total expense amount.
- Settlement amounts must be positive.
- Settlements must not exceed outstanding debts or receivables at the time of recording.
- The sum of group member balances must equal zero.

## API Overview

All endpoints are relative to the application base URL.

Protected endpoints require a valid Bearer JWT issued by the configured Keycloak realm.

### Identity

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/me` | Retrieve the authenticated application user |

### Groups

| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/api/groups` | Create a group |
| `GET` | `/api/groups` | Retrieve the authenticated user's groups |
| `GET` | `/api/groups/{groupId}` | Retrieve group details |
| `POST` | `/api/groups/{groupId}/members` | Add a group member |

### Expenses

| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/api/groups/{groupId}/expenses` | Create an expense |
| `GET` | `/api/groups/{groupId}/expenses` | Retrieve group expenses |
| `PUT` | `/api/groups/{groupId}/expenses/{expenseId}` | Update an expense |
| `DELETE` | `/api/groups/{groupId}/expenses/{expenseId}` | Delete an expense |

### Balances and Settlements

| Method | Endpoint | Description |
| --- | --- | --- |
| `GET` | `/api/groups/{groupId}/balances` | Calculate member balances |
| `GET` | `/api/groups/{groupId}/settlements/suggestions` | Generate settlement suggestions |
| `POST` | `/api/groups/{groupId}/settlements` | Record a settlement |
| `GET` | `/api/groups/{groupId}/settlements` | Retrieve settlement history |

Additional identity and AI endpoints are available through their respective controllers.

Refer to the REST controllers and Bruno collection for detailed request and response contracts.

## API Examples

### Get Group Balances

```http
GET /api/groups/{groupId}/balances
Authorization: Bearer <access-token>
```

Example response:

```json
[
  {
    "userId": "c70dfe20-61da-4a44-9f62-253a32b97d40",
    "balance": 50.00
  },
  {
    "userId": "d9871e0d-2ac5-42e1-9d09-52b5ba9135a2",
    "balance": -50.00
  }
]
```

### Get Settlement Suggestions

```http
GET /api/groups/{groupId}/settlements/suggestions
Authorization: Bearer <access-token>
```

Example response:

```json
[
  {
    "fromUserId": "d9871e0d-2ac5-42e1-9d09-52b5ba9135a2",
    "toUserId": "c70dfe20-61da-4a44-9f62-253a32b97d40",
    "amount": 50.00
  }
]
```

### Record a Settlement

```http
POST /api/groups/{groupId}/settlements
Authorization: Bearer <access-token>
Content-Type: application/json
```

Request body:

```json
{
  "toUserId": "c70dfe20-61da-4a44-9f62-253a32b97d40",
  "amount": 30.00
}
```

The authenticated user is automatically identified as the sender.

A successful request returns `201 Created` and the recorded settlement.

Example response:

```json
{
  "id": "ff38c75b-b203-4e50-89ce-d83456dd7c10",
  "groupId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
  "fromUserId": "d9871e0d-2ac5-42e1-9d09-52b5ba9135a2",
  "toUserId": "c70dfe20-61da-4a44-9f62-253a32b97d40",
  "amount": 30.00,
  "createdAt": "2026-12-01T12:00:00Z"
}
```

### Settlement Validation Error

A settlement violating the financial business rules returns `409 Conflict`.

Example response:

```json
{
  "type": "about:blank",
  "title": "Settlement not allowed",
  "status": 409,
  "detail": "Settlement amount exceeds the maximum allowed amount"
}
```

Business conflicts are represented using Spring's `ProblemDetail`.

### Get Settlement History

```http
GET /api/groups/{groupId}/settlements
Authorization: Bearer <access-token>
```

Returns recorded settlements belonging to the specified group.

Each settlement contains its identifier, group identifier, sender, recipient, amount, and creation timestamp.

## Security

The API delegates authentication to Keycloak and validates access tokens using Spring Security.

Authentication and authorization are treated as separate responsibilities.

Authentication establishes the identity of the requesting user.

Authorization verifies whether the authenticated user is allowed to perform a specific business operation.

The application uses internal user identifiers rather than external Keycloak subjects as domain identifiers.

Group-specific operations enforce membership-based authorization.

Financial operations additionally validate the participants and the authenticated user's role in the operation.

## Getting Started

### Prerequisites

- JDK 25.
- Docker.
- PostgreSQL 17.
- A configured Keycloak instance.
- An OpenAI API key for AI-powered features.
- Git.

The Gradle Wrapper is included in the repository. A separate Gradle installation is not required.

### 1. Clone the Repository

```bash
git clone <repository-url>
cd <repository-directory>
```

### 2. Configure PostgreSQL

Create a PostgreSQL database for the application.

Configure the database connection using Spring Boot configuration properties or environment variables.

Example environment variables:

```bash
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/splitpayment
SPRING_DATASOURCE_USERNAME=your_username
SPRING_DATASOURCE_PASSWORD=your_password
```

Flyway manages the database schema and applies migrations during application startup when enabled.

### 3. Configure Keycloak

Create or configure a Keycloak realm and the required clients.

Configure the JWT issuer URI:

```bash
SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI=http://localhost:8080/realms/your-realm
```

The issuer must match the issuer contained in access tokens generated by Keycloak.

The frontend client configuration must also match the configured realm and permitted redirect URIs.

### 4. Configure OpenAI

Configure the OpenAI API key for Spring AI:

```bash
SPRING_AI_OPENAI_API_KEY=your_api_key
```

Never commit credentials, API keys, access tokens, or production secrets to version control.

### 5. Run the Application

On macOS or Linux:

```bash
./gradlew bootRun
```

On Windows:

```powershell
.\gradlew.bat bootRun
```

### 6. Build the Application

```bash
./gradlew clean build
```

### 7. Test the API

Use the Bruno collection or another HTTP client.

The typical application workflow is:

1. Authenticate through Keycloak.
2. Resolve or synchronize the application user.
3. Create a group.
4. Add group members.
5. Record a shared expense.
6. Retrieve group balances.
7. Generate settlement suggestions.
8. Record a settlement.
9. Verify updated balances and settlement history.

## Testing

The project uses multiple testing strategies to verify domain behavior, application logic, persistence, architecture, and concurrency.

### Unit Tests

Unit tests verify:

- Domain models and value objects.
- Expense splitting.
- Balance calculation.
- Settlement suggestion calculation.
- Settlement validation.
- Application use cases.
- Authorization rules.

Technologies:

- JUnit 5.
- Mockito.
- AssertJ.

### Web Layer Tests

Spring MVC tests verify:

- REST endpoint behavior.
- Request validation.
- Response serialization.
- Authentication requirements.
- HTTP status codes.
- Exception handling.

### Persistence Integration Tests

Persistence integration tests use a real PostgreSQL database through Testcontainers.

They verify:

- Domain-to-persistence mapping.
- Repository behavior.
- Entity relationships.
- Database constraints.
- Expense creation, updates, and deletion.
- Settlement persistence.
- Flyway migrations.
- Transaction boundaries.

### Architecture Tests

ArchUnit is used to enforce architectural boundaries and prevent unwanted dependencies.

The architecture rules verify that:

- Domain classes do not depend on the API layer.
- Domain classes do not depend on the application layer.
- Domain classes do not depend on infrastructure.
- Domain classes do not depend on Spring or JPA.
- Application classes do not depend on infrastructure.
- Application classes do not depend on the API layer.
- API classes do not depend directly on infrastructure.
- Business modules remain free of cyclic dependencies.

### Concurrency Integration Tests

Concurrency tests use real PostgreSQL transactions running in separate Java threads.

The test suite includes:

| Test class | Responsibility |
| --- | --- |
| `GroupPessimisticLockingIT` | Verify database locking and transaction behavior |
| `RecordSettlementConcurrencyIT` | Verify financial consistency during concurrent operations |

Concurrency scenarios cover:

- Pessimistic lock acquisition.
- Mandatory transaction participation.
- Concurrent access to the same group.
- Lock release after commit.
- Lock release after rollback.
- Lock acquisition timeouts.
- Concurrent operations in different groups.
- Duplicate full settlement attempts.
- Concurrent partial settlements.
- Concurrent overpayment attempts.
- Settlement execution after rollback.
- Concurrent expense updates and settlements.

The tests use:

- `TransactionTemplate`.
- `ExecutorService`.
- `Future`.
- `CompletableFuture`.
- `CountDownLatch`.
- PostgreSQL lock monitoring functions.

Actual database blocking is verified using `pg_backend_pid()` and `pg_blocking_pids()` rather than relying exclusively on thread sleep durations.

### Run All Tests

```bash
./gradlew clean test
```

### Run Architecture Tests

```bash
./gradlew test --tests "*ArchitectureTest"
```

### Run Pessimistic Locking Tests

```bash
./gradlew test --tests "*GroupPessimisticLockingIT"
```

### Run Settlement Concurrency Tests

```bash
./gradlew test --tests "*RecordSettlementConcurrencyIT"
```

Docker must be running when executing Testcontainers-based integration tests.
