<div align="center">
  <img src="src/main/resources/com/orangia/images/logo/logo%20(2).png" alt="ORANGIA — orange farm management" width="128">
  <h1>ORANGIA</h1>
  <p><strong>Growing Smarter. Managing Better.</strong></p>
  <p>A role-based Java desktop application for organizing orange-farm operations, people, harvests, and financial workflows.</p>
  <p>
    <img alt="Java 21" src="https://img.shields.io/badge/Java-21-2F6B3B?logo=openjdk&logoColor=white">
    <img alt="JavaFX 21" src="https://img.shields.io/badge/JavaFX-21-EA7A18">
    <img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-JDBC-4169E1?logo=postgresql&logoColor=white">
    <img alt="Maven" src="https://img.shields.io/badge/Build-Maven-C71A36?logo=apachemaven&logoColor=white">
    <img alt="JUnit 5" src="https://img.shields.io/badge/Tests-JUnit%205-25A162?logo=junit5&logoColor=white">
  </p>
</div>

ORANGIA brings day-to-day farm records into one desktop workspace. It connects farm and parcel operations with workforce, attendance, harvest, shipment, accounting, and administrative workflows, while keeping each role within its authorized scope.

> **Project status:** Academic software project. Service-layer functionality and automated tests are present, but PostgreSQL integration and JavaFX screens have not been fully validated at runtime. See [Quality and verification](#quality-and-verification) before running the application.

## Contents

- [Why ORANGIA](#why-orangia)
- [Capabilities](#capabilities)
- [Workspaces and access](#workspaces-and-access)
- [Architecture](#architecture)
- [Data and stock rules](#data-and-stock-rules)
- [Repository map](#repository-map)
- [Documentation center](#documentation-center)
- [Getting started](#getting-started)
- [Quality and verification](#quality-and-verification)
- [Security and reliability](#security-and-reliability)
- [Screenshots](#screenshots)
- [Development and contributions](#development-and-contributions)
- [Where ORANGIA can grow](#where-orangia-can-grow)

## Why ORANGIA

Orange farms coordinate work across fields, people, harvests, shipments, and payments. When these records are scattered, it becomes harder to understand what happened, who is responsible, and what needs attention.

ORANGIA is designed to bring those workflows together in a desktop application for farm administrators, farm managers, human resources staff, and accountants. Its purpose is practical: organize operating information, preserve history, clarify responsibilities, and support decisions with consistent records.

The application is built for orange-farm management. It is not an AI product and does not currently provide forecasting or automated agronomic advice.

## Capabilities

The codebase contains the services, DAO layer, screens, and tests for the areas below. **Available** means code and service-level tests exist; it does not mean the full workflow has passed a live database and GUI acceptance test.

| Area | What it supports | Current verification |
|---|---|---|
| Sign-in and workspaces | Authentication, workspace selection, role-aware sessions, and access checks | Service and security tests; database-backed sign-in and GUI runtime remain unverified |
| Farms and parcels | Farm and parcel administration and farm-wide supervision | Services and screens present; PostgreSQL integration is not verified |
| Workforce | Worker records, dated farm assignments, and remuneration rates | RH services and tests present; database and GUI acceptance remain outstanding |
| Attendance | Farm-scoped attendance sheets, submission, RH review, and correction requests | Service tests present; migration 012 is still needed for the database concurrency guarantee |
| Payroll | Salary calculation and salary payment tracking by RH | Service tests present; database and GUI runtime remain unverified |
| Harvest and stock | Harvest records and calculated farm stock | Stock is derived from database views, not manually edited; PostgreSQL view execution remains unverified |
| Shipments and customers | Farm-side operational shipment details, accountant confirmation, customer records, billing, and payment tracking | Service tests present; live workflow remains unverified |
| Expenses | Farm expense requests and accounting review/recording of actual expenses | Service tests present; cross-role database workflow remains unverified |
| Reports and exports | Administrative, RH, and accounting report services with PDF/CSV support | Service tests exist; report presentation and GUI export remain unverified |
| Documents and notifications | Role-scoped document records and user notifications | Services and tests present; GUI runtime remains unverified |
| Audit and administration | Audit history, system parameters, and account administration | Service/security tests present; database integration remains unverified |
| Backup and restore | Scheduled and manual backup workflows, retention, backup history, and protected restore flow | Service tests use a simulated process; no real database dump or restore has been verified |

The application starts its automatic backup scheduler when launched. Verify the configured database and backup directory before opening the GUI.

## Workspaces and access

| Workspace | Responsibilities | Scope |
|---|---|---|
| **Administrator** | Manage user accounts, farms, parcels, and system settings; review audit history and global activity; manage backups | Global administration and supervision. Operational RH and accounting actions remain with their respective roles. |
| **Farm manager** (*Responsable de ferme*) | Maintain farm operations, record harvests and attendance, submit attendance sheets and expense requests, and prepare shipment operations | Limited to the farm assigned to the authenticated user. Shipment prices and payment details belong to Accounting. |
| **Human Resources** (*RH / Agent RH*) | Manage workers, assignments and rates; review attendance and correction requests; calculate salaries, record salary payments, and prepare RH reports | Workforce and payroll across farms; does not manage commercial payments or general expenses. |
| **Accounting** (*Comptable*) | Review harvest and calculated stock, manage customers, confirm shipments, handle commercial payments and expenses, and prepare financial reports | Global accounting scope. Can consult permitted payroll aggregates but does not manage worker salaries or salary payments. |

Services enforce permissions in addition to the UI's role-specific navigation. The [role and permission matrix](docs/roles&permissions.md) and the [official role specifications](docs/descreption-de-project/) provide the detailed rules.

User accounts are provisioned by the Administrator; public self-registration is not part of the documented workflow.

## Architecture

ORANGIA uses **MVC + DAO + Service**. The layers separate the JavaFX interface from business rules and PostgreSQL access:

```mermaid
flowchart LR
    User[User] --> View[JavaFX views<br/>FXML + CSS]
    View --> Controller[Controllers]
    Controller --> Service[Business services<br/>authorization + validation]
    Service --> DAO[DAO interfaces]
    DAO --> Impl[JDBC implementations]
    Impl --> DB[(PostgreSQL)]
    Service -.-> Security[Sessions and access policy]
    Service -.-> Tx[Transaction management]
    Service -.-> Audit[Audit and notifications]
```

- **Model** represents domain records shared across application layers.
- **DAO interfaces and implementations** define data operations and execute parameterized JDBC queries.
- **Services** coordinate business rules, authorization, validation, and multi-step operations.
- **Controllers** translate UI events into service calls and update JavaFX views.
- **FXML and CSS** define screens and their presentation.
- **Database** persists relational records, constraints, indexes, and views.

The code includes transaction commit/rollback handling for selected multi-write workflows, resource-safe JDBC patterns in DAO implementations, and JavaFX background-task helpers used by scoped screens. These mechanisms are not proven to cover every controller path; see the [as-built architecture review](docs/architecture.md).

## Data and stock rules

PostgreSQL stores related farm, parcel, worker, assignment, attendance, harvest, shipment, customer, payment, expense, document, notification, and audit records. JDBC access is organized through DAOs, while SQL changes are kept under [`database/migrations/`](database/migrations/).

The stock view calculates physical stock from valid recorded harvests less effective confirmed shipments. Draft shipments do not reduce stock; a pending revision or cancellation retains the previously confirmed shipment quantity until the workflow resolves. Stock is calculated by the database and is not entered as an editable balance.

Migration status matters: the registry records migrations 010–012 as not executed. Migration 012 adds a database uniqueness constraint for pending attendance corrections; until applied to a suitable database, service/DAO checks alone cannot guarantee uniqueness under concurrent requests. Read the [migration registry](docs/migrations-registre.md) and [database guide](docs/DB-designe.md) before any database setup. Never use the existing `orangia` or `orangia_test` databases for destructive test setup or migration validation.

## Repository map

```text
src/main/java/com/orangia/
├── controller/       JavaFX event handling and navigation
├── dao/              DAO interfaces and JDBC implementations
├── database/         Connection setup and transactions
├── exception/        Application and business exceptions
├── model/            Domain models
├── security/         Hashing, sessions, and authorization
├── service/          Business workflows and validation
├── util/             Shared utilities and background task support
└── validation/       Input validation

src/main/resources/com/orangia/
├── view/              FXML screens grouped by workspace
├── css/               Shared and workspace-specific styles
└── images/            Application visual assets

src/test/java/         JUnit 5 security, service, DAO, and integration tests
database/migrations/   Numbered PostgreSQL schema and migration scripts
docs/                  Setup, specifications, architecture, QA, and project notes
```

## Documentation center

Use this README as the starting point, then follow the document that matches your task.

| Document | Description |
|---|---|
| [Installation and configuration](docs/installation.md) | Windows prerequisites, database setup precautions, local JDBC configuration, build and launch |
| [As-built architecture](docs/architecture.md) | Current layer responsibilities, runtime flow, security, transaction and JavaFX task handling |
| [Database design](docs/DB-designe.md) | Schema domains, constraints, stock calculation, and migration status |
| [Roles and permissions](docs/roles&permissions.md) | Application access matrix and role boundaries |
| [User guide](docs/guide-utilisateur.md) | Existing screens, workflows, and verification status by workspace |
| [Tests and QA](docs/tests-qa.md) | Test organization, safe commands, latest recorded results, and verification gaps |
| [Delivery audit](docs/audit-livraison.md) | Delivery readiness, known limits, and demonstration checklist |
| [Migration registry](docs/migrations-registre.md) | Migration order and recorded execution evidence |
| [Project planning](docs/planning.md) | Project objectives, phases, and historical planning |
| [Use cases](docs/use_cases.md) | Use-case reference |
| [Architecture reference](docs/architecture-reference-initiale.md) · [database reference](docs/DB-designe-reference-initiale.md) · [role reference](docs/roles-permissions-reference-initiale.md) | Archived initial designs; consult the as-built documents above for current implementation |
| [Official specifications](docs/descreption-de-project/) | Detailed role requirements in PDF: administrator, farm manager, RH, and accounting |
| [Architecture diagrams](docs/diagrammes/) | Existing design diagram PDFs |
| [MVC architecture notes](docs/architecture-MVC.txt) | Additional architecture reference notes |

## Getting started

### Prerequisites

- JDK 21.
- Maven 3.9.x or a compatible installed version.
- PostgreSQL for application and integration use.
- PostgreSQL client tools `pg_dump` and `pg_restore` for backup and restoration features.

The project does not include a Maven wrapper. Its configured versions include Java release 21, JavaFX 21.0.7, PostgreSQL JDBC 42.7.7, JUnit 5.14.2, Maven Compiler Plugin 3.14.1, JavaFX Maven Plugin 0.0.8, and Surefire 3.5.4. See [`pom.xml`](pom.xml) for the complete dependency list.

### Configure a local database

1. Clone the repository and open its root directory.
2. Read the [installation guide](docs/installation.md) and migration registry before preparing a database.
3. Configure `src/main/resources/db.properties` for an explicitly authorized local development database. The committed file contains a placeholder, and `DatabaseConfig` does **not** load `.env` automatically. Do not commit real credentials.
4. For PostgreSQL integration tests, configure `src/test/resources/db.properties` to a dedicated disposable local database named `orangia_test_disposable*`. The tests require an explicit reset opt-in for destructive setup. Never point them at `orangia` or the existing `orangia_test`.
5. Review each migration and its prerequisites before applying it. Migration 005 is for historical schema alignment; scripts 006–009 contain demonstration accounts and must not be run against shared or production data.

### Build, test, and run

```powershell
mvn test
mvn javafx:run
```

`mvn test` compiles the application and tests, then runs JUnit through Surefire. Database-backed tests skip when their disposable-database safety conditions are not met. Review the test guide for the guarded integration setup.

Launching `mvn javafx:run` starts a daily backup scheduler that performs an initial backup at startup. Confirm the JDBC target, PostgreSQL tools, and backup directory before launching. No default credentials or existing database should be assumed safe.

## Quality and verification

The suite includes unit and service tests for authentication and authorization, farm scope, attendance and corrections, payroll, harvest/stock, shipments, payments, reports, documents, audit, and simulated backup/restore. DAO and PostgreSQL integration tests require the dedicated disposable database.

The latest recorded complete run in the [QA guide](docs/tests-qa.md) reports **440 tests: 382 passed, 0 failures, 0 errors, 58 skipped**. The skipped tests are PostgreSQL-backed and were intentionally guarded; they are not evidence of a successful live database integration. The same record notes that `mvn test` recompiled 180 production sources and 70 test sources. No current GUI runtime acceptance or real backup/restore is claimed.

## Security and reliability

- Passwords and the administrator access code are hashed with salted PBKDF2-HMAC-SHA-256.
- `SessionManager`, `AuthorizationService`, `RoleAccess`, and service checks enforce role and operation boundaries.
- Farm-scoped operations derive the Responsible user's farm from the authenticated actor in the reviewed services.
- DAO operations generally use try-with-resources; selected multi-step operations use explicit transactions and rollback handling.
- Input checks are present in service and validation layers; SQL access is parameterized in DAO code.
- Audit services record important operations. Documents are stored separately from database metadata and filtered by role/operation access.
- Backup/restore uses PostgreSQL client processes, confirmation, file checks, and a guard against restoring to database names `orangia` and `orangia_test`. Real restore has not been tested.
- Test reset guards require a local disposable database and explicit opt-in. Do not disable these guards to increase the passing count.

## Project team

ORANGIA is an academic team project organized around one project manager and five developers. Team responsibilities and sprint planning are maintained in the [project plan](docs/planning.md).

- **Project manager:** Ilyas el Koutou
- **Developers:** Moncif Zouhair, Fatine Chehoun, Idriss Kabel, Bassma Bouaou, and Imane El Guettabi

## Screenshots

No verified application screenshots are currently available. The repository contains a project logo and background artwork, not captured application screens. Add reviewed screenshots here after a safe JavaFX demonstration is available; do not present design artwork as an application screenshot.

## Development and contributions

There is no `CONTRIBUTING.md` or formal pull-request policy in the repository. A practical team workflow is:

1. Start from the agreed team branch and create a focused feature or fix branch.
2. Keep changes small and use descriptive commit messages.
3. Preserve the MVC/DAO/Service boundaries and verify authorization in services, not only in the UI.
4. Run relevant unit tests; run PostgreSQL integration tests only against a verified disposable database.
5. Update the relevant documentation and open a pull request for teammate review before merging.

Confirm any branch protection or merge rules with the repository maintainers; this README does not imply that GitHub protections are configured.

## Where ORANGIA can grow

The current desktop architecture gives the team a base for future work. These are **ideas for evaluation**, not current capabilities:

- Interactive farm and parcel maps, with parcel-level performance views.
- Richer operational dashboards and data visualizations.
- More flexible exports and report presentation.
- Stronger notification workflows and traceability views.
- A mobile companion or web interface for field teams.
- Cloud synchronization or API integrations, with a security and deployment design.
- Research into harvest forecasting or AI-assisted agronomic decision support.

Each direction should be assessed against farm workflows, data quality, connectivity, privacy, and the team's maintenance capacity before implementation.

## Project vision

ORANGIA is an engineering effort to bring structure, traceability, and digital organization to orange-farm management. By connecting field operations with people and business workflows in one role-aware system, it aims to make the work easier to follow and the information easier to trust—one well-designed workflow at a time.
