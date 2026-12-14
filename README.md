# FinanZas Backend

REST API for **FinanZas**, a personal finance manager that tracks income and expenses. Built with Java and Spring Boot, it persists data in PostgreSQL and serves the [FinanZas frontend](https://github.com/dimitrimonteiro/finanZas-frontend), a React dashboard.

## Tech stack

- **Java 17**
- **Spring Boot 3.5.5** — application framework
- **Spring Data JPA** — persistence layer
- **PostgreSQL** — relational database
- **Lombok** — boilerplate reduction
- **Maven** — build and dependency management
- **Docker** — container image (`Dockerfile` included)

## API endpoints

Income (`entradas`) and expenses (`saidas`) expose the same CRUD operations:

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/entradas` | List all income entries |
| `GET` | `/api/entradas/{id}` | Get an income entry by ID |
| `POST` | `/api/entradas` | Create an income entry |
| `PUT` | `/api/entradas/{id}` | Update an income entry |
| `DELETE` | `/api/entradas/{id}` | Delete an income entry |
| `GET` | `/api/saidas` | List all expense entries |
| `GET` | `/api/saidas/{id}` | Get an expense entry by ID |
| `POST` | `/api/saidas` | Create an expense entry |
| `PUT` | `/api/saidas/{id}` | Update an expense entry |
| `DELETE` | `/api/saidas/{id}` | Delete an expense entry |

## Getting started

### Prerequisites

- JDK 17
- PostgreSQL

### Database setup

Create the database:

```bash
psql -U postgres
CREATE DATABASE finanzas;
\q
```

Then set your credentials in `src/main/resources/application.properties`:

```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/finanzas
spring.datasource.username=<your-username>
spring.datasource.password=<your-password>
spring.datasource.driver-class-name=org.postgresql.Driver
spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true
```

Tables are created automatically by Hibernate on startup.

### Run

```bash
git clone https://github.com/dimitrimonteiro/finanZas-backend.git
cd finanZas-backend
./mvnw spring-boot:run
```

The API starts on port `8080`. CORS is configured in `CorsConfig.java` to accept requests from the frontend at `http://localhost:3000`. You can exercise the endpoints with Postman or Insomnia before connecting the frontend.

## Roadmap

- Authentication and multi-user support
- Automated tests (unit and integration with Testcontainers)
- API documentation with OpenAPI/Swagger
- CI pipeline with GitHub Actions

## Related repositories

- [FinanZas Frontend](https://github.com/dimitrimonteiro/finanZas-frontend) — React dashboard
- [FinanZas WhatsApp Bot](https://github.com/dimitrimonteiro/finanZas-bot-whatsapp) — WhatsApp integration

---

Built by [Dimitri Monteiro](https://github.com/dimitrimonteiro).
