# EventTix Orders — Step-by-Step Implementation Plan

**Spec:** [spec.md](file:///C:/Users/Admin/Downloads/AIDD_Hackathon01_Exam11_starter-kit/starter-kit/docs/spec.md)
**Conventions:** [AGENTS.md](file:///C:/Users/Admin/Downloads/AIDD_Hackathon01_Exam11_starter-kit/starter-kit/AGENTS.md)

## Step 1: Repository & Documentation Setup (Commit 1 & 2)
- **Actions:** Initialize git repository on unmodified starter-kit (Commit 1). Add `AGENTS.md`, `docs/spec.md`, `docs/plan.md` (Commit 2).
- **Verification:** `git log --oneline` shows initial starter-kit commit followed by docs commit; `git status` is clean.

## Step 2: Backend Domain, Pagination, Filter, Cancel & Add Tickets (4.1 & 4.2) (Commit 3)
- **Files:**
  - Create `backend/src/main/java/com/eventtix/model/TicketAddition.java`
  - Create `backend/src/main/java/com/eventtix/repository/TicketAdditionRepository.java`
  - Create `backend/src/main/java/com/eventtix/dto/AddTicketsRequest.java`
  - Modify `backend/src/main/java/com/eventtix/service/TicketOrderService.java`
  - Modify `backend/src/main/java/com/eventtix/controller/TicketOrderController.java`
  - Create unit/MockMvc tests in `backend/src/test/java/com/eventtix/TicketOrderServiceTest.java`
- **Verification:** `.\gradlew.bat test` passes all 4.1 & 4.2 cases (ceil pagination, out-of-range page, invalid `page`/`size`/`ticketType` -> 400, cancel >= 3 days / < 3 days / missing -> 404, add tickets fee for 1-2 vs 3-6, exact capacity allowed, over-capacity -> 409, 3rd add -> 409, today/past event -> 409, non-integer `addedTickets` -> 400).

## Step 3: Backend Payment, Rescheduled Refund & Sales Report (4.3) (Commit 4)
- **Files:**
  - Create `backend/src/main/java/com/eventtix/dto/PayOrderRequest.java`
  - Create `backend/src/main/java/com/eventtix/dto/SalesReportResponse.java`
  - Modify `backend/src/main/java/com/eventtix/repository/TicketOrderRepository.java`
  - Modify `backend/src/main/java/com/eventtix/service/TicketOrderService.java`
  - Modify `backend/src/main/java/com/eventtix/controller/TicketOrderController.java` (and/or `ReportController.java`)
  - Expand `backend/src/test/java/com/eventtix/TicketOrderServiceTest.java`
- **Verification:** `.\gradlew.bat test` passes all 4.3 cases (no discount, `TIX10` 10%, `TIX10` 150k cap, wrong case/code or 1-ticket `TIX10` -> 400, pay on `TODAY` allowed, past event -> 409, already PAID/CANCELLED -> 409, rescheduled PAID cancel refunds `finalAmount`, non-rescheduled PAID cancel -> 409, report counts/rate/revenue and invalid date/`from > to` -> 400).

## Step 4: Frontend React UI (4.1–4.3) (Commit 5)
- **Files:**
  - Modify `frontend/src/api/ordersApi.js`
  - Modify `frontend/src/App.jsx`
  - Modify `frontend/src/styles.css`
- **Verification:** `npm run build` in `frontend/` completes with 0 errors; no console errors when exercising filters, pagination, cancel, add tickets + history reload, payment with `TIX10`, rescheduled refund, and sales report.

## Step 5: Code Review (`sample-agent.diff`), Live E2E Verification & Submission (Commit 6)
- **Actions:**
  - Reset DB using `database/init.sql`, start backend with `.\gradlew.bat bootRun`, run frontend `npm run dev`, execute full end-to-end API & UI test scenarios for 4.1–4.3 and capture real command inputs/outputs.
  - Document the 3 defects in `sample-agent.diff` in `submission.md` Section 5.
  - Fill all sections of `submission.md`, verify `git diff --stat`, `git status`, `npm run build`.
- **Verification:** Clean `git status`, no `.env`/`build`/`node_modules` tracked, >= 4 commits total.
