# FinanZas Backend

[![CI](https://github.com/dimitrimonteiro/finanZas-backend/actions/workflows/ci.yml/badge.svg)](https://github.com/dimitrimonteiro/finanZas-backend/actions/workflows/ci.yml)

REST API for **FinanZas**, a personal finance manager. It tracks income and
expenses, monthly budgets per category, savings goals with contributions and
recurring transactions, and it powers both the
[FinanZas frontend](https://github.com/dimitrimonteiro/finanZas-frontend)
(React dashboard) and the
[FinanZas WhatsApp bot](https://github.com/dimitrimonteiro/finanZas-bot-whatsapp),
which lets a linked user record transactions from chat.

Highlights:

- **Natural-language quick add** — `POST /api/lancamentos/rapido` turns
  *"gastei 50 no mercado"* into a draft transaction (rule-based pt-BR parser,
  no external AI calls) that is only persisted after explicit confirmation.
- **Monthly insights** — totals, category breakdown, month-over-month change,
  budget usage with 80%/100% alerts and a safe-to-spend figure.
- **CSV export/import** for data portability (LGPD).
- **Scoped bot access** — the WhatsApp bot authenticates with a shared key
  but is restricted to an allowlist of routes; it cannot edit or delete
  arbitrary financial records (its only financial delete is undoing the
  most recent transaction; it can also unlink its own number).

## Tech stack

- **Java 17**, **Spring Boot 3.5.5** (Web, Data JPA, Security, Validation)
- **PostgreSQL** via Hibernate/JPA
- **Firebase Authentication** — ID tokens validated as an OAuth2 resource
  server (signature, issuer and audience checked against Google's JWKs)
- **Maven** build, **Docker** multi-stage image (non-root runtime user)
- **JUnit 5 / Mockito** unit tests (no database required)

## Authentication

Every `/api/**` route requires authentication; the only public endpoints
are CORS preflight, `/error`, `/health` and the HMAC-validated Mercado
Pago webhook (`POST /api/assinatura/webhook`).

**Web clients** send a Firebase ID token:

```http
Authorization: Bearer <firebase-id-token>
```

The token's `sub` claim (Firebase UID) is the user id; every query is scoped
to it, so users can only ever see their own records.

**The WhatsApp bot** sends two headers instead:

```http
X-Bot-Key: <shared secret>
X-Whatsapp-Id: 5561999999999@c.us
```

A user links their number from the web app: the API issues a single-use,
10-minute link code (`POST /api/whatsapp/codigo`), the user sends it to the
bot, and the bot redeems it (`POST /api/whatsapp/vincular`, rate-limited).
After that the bot acts on behalf of the linked user — but only on an
allowlist of routes: create/list income and expenses and their totals, read
budgets, goals and goal contributions, quick-add, undo the most recent
transaction, read insights, and check/remove its own link. Updates, deletes by id, recurring
transactions, goal management, link-code generation and CSV export/import
are web-only. A leaked bot key therefore cannot wipe or rewrite an account.

## API endpoints

Income categories: `salario`, `freelance`, `investimento`, `presente`,
`reembolso`, `outros`. Expense categories: `moradia`, `alimentacao`,
`transporte`, `lazer`, `saude`, `educacao`, `assinaturas`, `outros`
(`metas` is reserved for goal contributions). Amounts are `BigDecimal`,
dates are ISO `yyyy-MM-dd`, errors use `{"erro": "...", "status": 400}`
(pt-BR message; validation failures add a `detalhes` list).

### Transactions

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/entradas` | List the user's income entries |
| `GET` | `/api/entradas/total` | Sum of all income |
| `GET` | `/api/entradas/{id}` | Get an income entry |
| `POST` | `/api/entradas` | Create an income entry |
| `PUT` | `/api/entradas/{id}` | Update an income entry |
| `DELETE` | `/api/entradas/{id}` | Delete an income entry |
| `GET` | `/api/saidas` | List the user's expenses |
| `GET` | `/api/saidas/total` | Sum of all expenses |
| `GET` | `/api/saidas/{id}` | Get an expense |
| `POST` | `/api/saidas` | Create an expense |
| `PUT` | `/api/saidas/{id}` | Update an expense (goal contributions are read-only here) |
| `DELETE` | `/api/saidas/{id}` | Delete an expense |
| `POST` | `/api/lancamentos/rapido` | Natural-language quick add (draft + confirm) |
| `POST` | `/api/lancamentos/desfazer-ultimo` | Undo: delete the user's most recent transaction (returns it; 404 if none, 409 if it is a goal contribution) |

Quick add example — draft first, then confirm:

```http
POST /api/lancamentos/rapido
{"text": "paguei R$ 1.200 de aluguel ontem", "confirm": false}

→ {"confirmado": false, "id": null, "tipo": "saida", "valor": 1200.00,
   "categoria": "moradia", "descricao": "Aluguel", "data": "2026-12-14"}
```

Resend with `"confirm": true` to persist it. The parser understands pt-BR
amounts (`50`, `50,90`, `R$ 1.200`, `2 mil`, `1 milhão`, `50 centavos` and
composites like `2 mil e 500` or `50 reais e 90 centavos`), income/expense
verbs (*gastei/paguei/comprei* vs *recebi/ganhei/vendi*, salary implies
income), category keywords and date hints (*hoje*, *ontem*, *anteontem*,
`dd/MM`, `dia 5`, `10 de dezembro`). Quantities are not mistaken for money
(`comprei 2,5 kg de carne por 40` is 40.00). Ambiguous text — two amounts,
two different dates, malformed amounts like `50.90.10` — returns `400` with
an explanation instead of guessing.

### Budgets, goals, recurring

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/orcamentos` | List monthly budget limits per category |
| `PUT` | `/api/orcamentos/{categoria}` | Create/update a category budget |
| `DELETE` | `/api/orcamentos/{categoria}` | Remove a category budget |
| `GET` | `/api/metas` | List savings goals |
| `POST` | `/api/metas` | Create a goal |
| `PUT` | `/api/metas/{id}` | Update a goal |
| `DELETE` | `/api/metas/{id}` | Delete a goal (contributions become plain expenses) |
| `GET` | `/api/metas/{id}/aportes` | List a goal's contributions |
| `POST` | `/api/metas/{id}/aportes` | Add a contribution (creates a linked expense) |
| `DELETE` | `/api/metas/{id}/aportes/{saidaId}` | Remove a contribution |
| `GET` | `/api/recorrentes` | List recurring transaction templates |
| `POST` | `/api/recorrentes` | Create a recurring template |
| `PUT` | `/api/recorrentes/{id}` | Update a recurring template |
| `DELETE` | `/api/recorrentes/{id}` | Delete a recurring template |
| `POST` | `/api/recorrentes/gerar` | Materialize this month's recurring transactions (idempotent) |

### Shared spaces (couple/family)

A shared space groups members (`DONO` + `MEMBRO`s) who see and edit the
same records. `Entrada`, `Saida` and `MetaFinanceira` carry an optional
`espacoId`: `null` is a personal record, a value shares it with every
member of that space (`userId` still records who created it). Goal
contributions inherit the goal's `espacoId`. Creating/updating a record
with an `espacoId` the caller does not belong to returns 404, as does any
access to a space/record the caller is not part of (existence is not
leaked). Only the owner invites, removes members, renames or deletes the
space. When a member leaves or is removed, shared records stay in the
space; when the owner leaves, ownership passes to the oldest member, and
deleting a space (or the sole owner leaving) turns its records back into
personal records of their creators instead of deleting them.

Invites are single-use codes (`XXXX-XXXX`, 7 days, only the SHA-256 hash
is stored; the plaintext is returned once at creation), optionally bound
to an e-mail — then only that account (JWT `email` claim) can accept.
Accept errors: 404 unknown code, 410 expired, 409 already used/revoked or
already a member, 403 invite addressed to another e-mail.

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/espacos` | List my spaces (`papel`, `dono`, `totalMembros`) |
| `POST` | `/api/espacos` | Create a space (`{"nome": "..."}`), caller becomes `DONO` |
| `GET` | `/api/espacos/{id}` | Space detail (members only) |
| `PUT` | `/api/espacos/{id}` | Rename (owner only) |
| `DELETE` | `/api/espacos/{id}` | Delete (owner only; records revert to personal) |
| `GET` | `/api/espacos/{id}/membros` | List members (`userId`, `email`, `nome`, `papel`, `voce`) |
| `DELETE` | `/api/espacos/{id}/membros/{userId}` | Remove a member (owner only) |
| `POST` | `/api/espacos/{id}/sair` | Leave the space |
| `POST` | `/api/espacos/{id}/convites` | Create invite (`{"email": "..."}` optional; owner only) → includes `codigo` once |
| `GET` | `/api/espacos/{id}/convites` | List invites (owner only; `codigo` always null) |
| `DELETE` | `/api/espacos/{id}/convites/{conviteId}` | Revoke an invite (owner only) |
| `GET` | `/api/espacos/convites/pendentes` | Pending invites addressed to my e-mail |
| `POST` | `/api/espacos/convites/aceitar` | Accept an invite (`{"codigo": "XXXX-XXXX"}` or `{"conviteId": 1}` for e-mail invites) |

List/total endpoints (`/api/entradas`, `/api/saidas`, `/api/metas`, their
`/total`s, `/api/insights/resumo`, `/api/insights/projecao`) accept
`?escopo=pessoal|compartilhado|tudo` (default `tudo` = personal + shared,
identical to the old behaviour for users without a space) and
`?espacoId={id}` to narrow to one space. Budgets, recurring templates,
cards, alerts, CSV export/import and undo remain personal (creator-scoped).
Quick-add also accepts an optional `espacoId`.

### Insights and CSV portability

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/insights/resumo?mes=YYYY-MM` | Monthly summary (defaults to current month) |
| `GET` | `/api/export/transacoes.csv` | Download all the user's transactions as CSV |
| `POST` | `/api/import/transacoes` | Import transactions from a CSV upload (`file` part) |

The insights summary returns income/expense totals and balance, category
breakdowns with percentages, the previous month's totals with percentage
changes, per-category budget usage (`status`: `ok` < 80%, `warning` ≥ 80%,
`exceeded` ≥ 100%) and `podeGastar` (safe to spend):

```
podeGastar = monthIncome − monthExpenses
             − Σ max(budgetLimit − spentInCategory, 0)   (per budgeted category)
```

CSV format (export; import also accepts `;` delimiter, decimal comma and
`dd/MM/yyyy` dates):

```csv
tipo,descricao,categoria,valor,data
entrada,Salário,salario,5000.00,2026-12-05
saida,Mercado,alimentacao,50.90,2026-12-15
```

Import validates every row, imports the valid ones for the authenticated
user (ownership is never taken from the file) and reports skipped rows with
line numbers and reasons. Validation is strict: impossible dates
(`31/02/2026`) and amounts with more than 2 decimal places are error rows,
never silently adjusted or rounded. Goal contributions export with the
reserved `metas` category and import back as plain `outros` expenses, so an
export → import round-trip preserves every amount; the goal link, the
fixed/variable type and recurring-template links are not part of the CSV
format. Uploads are limited to 2 MB / 5,000 rows, and an import is
transactional (all valid rows land together or none do). Re-importing the
same file duplicates its rows — there is no deduplication.

### Pro plan / billing

Pro is **R$ 9,90/month** or **R$ 79,90/year** (BRL), paid via Mercado Pago.
Launch posture: `BILLING_ENFORCEMENT=false` (default) liberates Pro for
everyone — gating (`AssinaturaService.temAcessoPro`/`exigirPro`) never
blocks anyone until enforcement is turned on deliberately, and
`PRO_ALLOWLIST` (comma-separated e-mails/UIDs) always has Pro even then.

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/assinatura` | Current plan, effective plan, prices, period end |
| `POST` | `/api/assinatura/checkout` | Start checkout (`{"periodo":"MENSAL"|"ANUAL"}`) |
| `POST` | `/api/assinatura/cancelar` | Cancel (access kept until period end; idempotent) |
| `POST` | `/api/assinatura/webhook` | Mercado Pago webhook (public, HMAC-validated) |

Checkout is a placeholder until a Mercado Pago account exists: without
`MERCADOPAGO_ACCESS_TOKEN` it returns `503 {disponivel:false, ...}` and
charges nothing; with a token it returns `501` until preapproval creation
is wired and sandbox-tested. The webhook refuses to process anything
without `MERCADOPAGO_WEBHOOK_SECRET`, and with one it validates the
`x-signature` HMAC before applying any status — Pro is never granted on
the client's word.

### WhatsApp link

| Method | Endpoint | Who | Description |
|---|---|---|---|
| `POST` | `/api/whatsapp/codigo` | Web | Generate a single-use link code (10 min) |
| `GET` | `/api/whatsapp/vinculos` | Web | List linked numbers (masked) |
| `DELETE` | `/api/whatsapp/vinculos` | Web | Unlink all numbers |
| `POST` | `/api/whatsapp/vincular` | Bot | Redeem a link code for a number |
| `GET` | `/api/whatsapp/status` | Bot | Check whether the number is linked |
| `DELETE` | `/api/whatsapp/vinculo` | Bot | Unlink its own number |

## Configuration

All configuration comes from environment variables — never commit secrets
(`.env` is git-ignored):

| Variable | Required | Description |
|---|---|---|
| `DATABASE_URL` | yes | JDBC URL, e.g. `jdbc:postgresql://localhost:5432/finanzas` |
| `DATABASE_USERNAME` | yes | Database user |
| `DATABASE_PASSWORD` | yes | Database password |
| `FIREBASE_PROJECT_ID` | no | Firebase project used to validate ID tokens |
| `CORS_ALLOWED_ORIGINS` | no | Comma-separated allowed origins (default `http://localhost:3000`) |
| `BOT_API_KEY` | no | Shared secret for the WhatsApp bot; empty disables bot auth |

## Running

Prerequisites: JDK 17 and PostgreSQL (or Docker).

```bash
createdb finanzas
export DATABASE_URL=jdbc:postgresql://localhost:5432/finanzas
export DATABASE_USERNAME=postgres
export DATABASE_PASSWORD=<your-password>
export BOT_API_KEY=<long-random-secret>   # optional, enables the bot

./mvnw spring-boot:run
```

The API starts on port `8080`. Tables are created/updated by Hibernate
(`ddl-auto=update`) on startup.

With Docker:

```bash
docker build -t finanzas-backend .
docker run -p 8080:8080 \
  -e DATABASE_URL=jdbc:postgresql://host.docker.internal:5432/finanzas \
  -e DATABASE_USERNAME=postgres \
  -e DATABASE_PASSWORD=<your-password> \
  finanzas-backend
```

## Tests

```bash
./mvnw test
```

Unit tests cover the bot route allowlist and auth filter, the undo-last
service, the quick-add parser, the insights aggregation, CSV
generation/parsing and the error contract. They run without a database or
Firebase. GitHub Actions runs the suite on every push and pull request
(see the CI badge above), and the Docker image build runs it too.

## Architecture

```
src/main/java/com/finanzas/finanzas/
├── controller/   REST endpoints (ownership-scoped via UsuarioAtual)
├── dto/          request/response records for the newer endpoints
├── model/        JPA entities (Entrada, Saida, Orcamento, MetaFinanceira,
│                 RecorrenteTransacao, VinculoWhatsapp)
├── repository/   Spring Data JPA repositories
├── security/     Firebase JWT resource server, bot auth filter + route policy
├── service/      quick-add parser (interface + rule-based impl), insights
│                 calculator, CSV service, WhatsApp link codes
└── config/       error handling, injectable Clock (America/Sao_Paulo)
```

Design notes: money is `BigDecimal` end to end; the quick-add parser sits
behind an interface so an LLM implementation can replace the rules later;
insights aggregation is a pure function, unit-tested without Spring.

## Known limitations / roadmap

- No OpenAPI/Swagger documentation yet; errors use the `{"erro", "status"}`
  contract rather than RFC 7807 `application/problem+json`.
- Schema is managed by Hibernate `ddl-auto=update` — Flyway migrations and
  database constraints/indexes are planned.
- WhatsApp link codes and rate limits are in-memory (single instance).
- Recurring transactions are generated on demand, not by a scheduler.
- No credit-card/installment tracking yet.

## Related repositories

- [FinanZas Frontend](https://github.com/dimitrimonteiro/finanZas-frontend) — React dashboard
- [FinanZas WhatsApp Bot](https://github.com/dimitrimonteiro/finanZas-bot-whatsapp) — WhatsApp integration

---

Built by [Dimitri Monteiro](https://github.com/dimitrimonteiro).
