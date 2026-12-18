# AGENTS.md — EventTix Orders Project Conventions

## 1. Repository Layout & Scope Boundaries
- `eventtix-orders/backend/` — Spring Boot 3.3.5 (Java 17 toolchain) REST API + JPA/MySQL.
- `eventtix-orders/frontend/` — React 18 + Vite UI (`npm run build` must succeed with zero errors).
- `eventtix-orders/database/init.sql` — Grading reset/seed script. **NEVER modify `init.sql`.** Any new tables (e.g., `ticket_additions`) must be managed automatically via JPA (`spring.jpa.hibernate.ddl-auto=update`).
- `sample-agent.diff` — Reference diff for code review (Section 4.4). **NEVER modify `sample-agent.diff`.**
- `eventtix-orders/.env` — Runtime config (`EVENTTIX_TODAY=2026-12-19`). **NEVER modify `EVENTTIX_TODAY` and NEVER commit `.env`.**

## 2. Coding & Naming Conventions (Verifiable)
- **Language:** All new filenames, Java classes, methods, fields, DTOs, repositories, DB tables, DB columns, JSON keys, and React component/API identifiers MUST use meaningful English names (e.g., `TicketAddition`, `ticket_additions`, `PayOrderRequest`, `SalesReportResponse`). Existing Vietnamese UI labels in `App.jsx` stay Vietnamese.
- **System Date (`TODAY`):** Always inject and read `orderService.getToday()` (backed by `${eventtix.today:2026-12-19}` / `EVENTTIX_TODAY`). **Never** call `LocalDate.now()` or hardcode `"2026-12-19"` in business logic.
- **No Hardcoded Grading Data:** Never hardcode sample event IDs, order IDs, event dates, or prices. All business logic must compute from persisted `Event` and `TicketOrder` entities.
- **Monetary Values:** All VND money fields (`ticketAmount`, `addedFee`, `fee`, `discount`, `finalAmount`, `refundAmount`, `totalRevenue`) are integers (`int` or `long`).
- **Error Contract:** Always throw `ApiException(HttpStatus, message)` so `GlobalExceptionHandler` returns `{ "error": "..." }` with:
  - `400 Bad Request` — malformed JSON, missing/non-integer/out-of-range query/body params, invalid `ticketType`/`status`/`discountCode`, `TIX10` on `quantity < 2`, invalid report date or `from > to`.
  - `404 Not Found` — unknown `orderId` or `eventId`.
  - `409 Conflict` — order status violation, event date rule violation, capacity exceeded, or max add count exceeded.
  - Never expose raw `500` errors on missing entities (`Optional.get()`) or bad inputs.

## 3. Verification Commands
- Backend tests: `cd eventtix-orders/backend && .\gradlew.bat test`
- Backend run: `cd eventtix-orders/backend && .\gradlew.bat bootRun`
- Frontend build: `cd eventtix-orders/frontend && npm run build`
- Git hygiene: `git status` must stay clean; never commit `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, or `frontend/dist/`.
