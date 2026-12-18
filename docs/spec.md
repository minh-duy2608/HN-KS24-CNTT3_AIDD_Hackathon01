# EventTix Orders — Functional & Edge-Case Specification (Exam 11)

## 1. System Rules & Data Model
- **System Date (`TODAY`):** Read from `EVENTTIX_TODAY` (`.env`, default `2026-12-19`).
- **Events (`events`):** Have `eventDate`, `standardPrice`, `vipPrice`, `standardCapacity`, `vipCapacity`, `rescheduled` (`boolean`).
- **Ticket Holding & Capacity:** Held tickets for `(eventId, ticketType)` = `SUM(quantity)` across orders with `status IN ('PENDING', 'PAID')`. `STANDARD` and `VIP` capacities are independent. `CANCELLED` orders hold 0 seats.
- **New History Table (`ticket_additions`):** Auto-created by Hibernate (`ddl-auto=update`), storing `id`, `order_id`, `old_quantity`, `new_quantity`, `added_tickets`, `fee`, `created_at`.

## 2. Requirements & Edge Cases

### 2.1 Section 4.1 — Pagination, TicketType Filter & Cancellation
- **`GET /api/orders`** (params: `status`, `ticketType`, `page`, `size`):
  - `page`: optional (default `1`). If present and non-blank, must be an integer `>= 1`; otherwise `400`.
  - `size`: optional (default `10`). If present and non-blank, must be an integer in `1..50`; otherwise `400`.
  - `status`: optional (`PENDING`, `PAID`, `CANCELLED`). Any other non-blank value -> `400`.
  - `ticketType`: optional (`STANDARD`, `VIP`). Any other non-blank value -> `400`.
  - Filters apply together (`status` AND `ticketType`) ordered by `id ASC`.
  - `totalItems = filtered.size()`; `totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size)`.
  - Slice `[(page - 1) * size, min(page * size, totalItems))`. If `(page - 1) * size >= totalItems` -> return `200` with `orders: []`, `page: page`, `totalItems`, `totalPages`.
- **`POST /api/orders/{id}/cancel`**:
  - Order missing -> `404`.
  - `status == CANCELLED` -> `409`.
  - `status == PENDING`: require `ChronoUnit.DAYS.between(TODAY, event.eventDate) >= 3`; if `< 3` -> `409`. Update `status = CANCELLED` (keep DB row).
  - `status == PAID`: governed by the **Self-Decided Rule** below (Section 2.4).
- **UI:** Ticket type dropdown (`STANDARD` / `VIP`), `Huỷ` button per order row.

### 2.2 Section 4.2 — Add Tickets & History
- **`GET /api/orders/{id}`**: Returns `{ "order": ..., "history": [...] }`; `404` if order missing.
- **`POST /api/orders/{id}/add-tickets`** (body `{ "addedTickets": int }`):
  - `addedTickets` missing, null, non-integer (including floats like `2.5` or strings), `< 1`, or `> 6` -> `400`.
  - Order missing -> `404`.
  - `order.status != PENDING` -> `409`.
  - `event.eventDate <= TODAY` (`!eventDate.isAfter(TODAY)`) -> `409`.
  - `order.addCount >= 2` -> `409`.
  - `heldTickets(eventId, ticketType) + addedTickets > event.capacityFor(ticketType)` -> `409` (order unchanged). Equality (`== capacity`) IS allowed.
  - Note: 6-ticket limit applies only at order creation; after adding tickets, an order can exceed 6 tickets up to remaining capacity.
  - **Fee calculation:**
    - First `min(addedTickets, 2)` tickets of this addition: full `ticketPrice`.
    - Remaining `max(0, addedTickets - 2)` tickets: `15%` off per ticket (`Math.round(ticketPrice * 85.0 / 100.0)`).
  - Persist: `quantity += addedTickets`, `addCount += 1`, `addedFee += fee`; insert `TicketAddition` row with `oldQuantity`, `newQuantity`, `addedTickets`, `fee`, `createdAt = TODAY`.
  - Return `200`: `{ "order": savedOrder, "fee": fee, "history": fullHistoryOrderedByIdAsc }`.
- **UI:** "Thêm vé" action on `PENDING` orders and "Lịch sử" view per order, backed by MySQL so history survives page reload.

### 2.3 Section 4.3 — Payment, Discount Code & Sales Report
- **`POST /api/orders/{id}/pay`** (optional body `{ "discountCode": "..." }`):
  - Order missing -> `404`.
  - `order.status != PENDING` -> `409`.
  - `event.eventDate < TODAY` -> `409`. (`eventDate == TODAY` IS allowed.)
  - `subtotal = order.ticketAmount + order.addedFee`.
  - `discountCode`:
    - Omitted, `null`, or blank -> `discount = 0`, `discountCode = null`.
    - Exact match `"TIX10"` (case-sensitive):
      - If `order.quantity < 2` -> `400`.
      - `discount = Math.min(150_000, subtotal * 10 / 100)`.
    - Any other value (including `"tix10"`) -> `400`.
  - `finalAmount = subtotal - discount`.
  - Save `discountCode`, `discount`, `finalAmount`, `status = PAID`, `paidDate = TODAY`. Return `{ "order": savedOrder }`.
  - Once `PAID`: cannot add tickets (`409`), cannot pay again (`409`), cannot cancel (`409`) except per Section 2.4.
- **`GET /api/reports/sales?from=YYYY-MM-DD&to=YYYY-MM-DD`**:
  - Missing/blank `from` or `to`, invalid calendar date (e.g. `2026-02-30`), or `from > to` -> `400`.
  - Include orders where `status == PAID` AND `paidDate != null` AND `from <= paidDate <= to` (inclusive). Ignore `CANCELLED` orders.
  - Return `{ "from", "to", "paidOrders", "discountedOrders", "discountRatePercent", "totalRevenue" }`:
    - `discountRatePercent = paidOrders == 0 ? 0 : (int) Math.round(discountedOrders * 100.0 / paidOrders)`.
    - `totalRevenue = SUM(finalAmount)`.
- **UI:** Payment dialog/panel with optional `discountCode` input; Sales Report panel with `from`/`to` date pickers.

### 2.4 Self-Decided Rule — Cancelling `PAID` Orders of Rescheduled Events (Section 4.3)
- **Câu hỏi (Question):** Khách đã thanh toán (`PAID`) cho đơn vé thuộc sự kiện đổi giờ (`rescheduled = 1`, VD sự kiện #2 *Jazz by the Lake*) có được huỷ đơn và trả vé hay không?
- **Quyết định (Decision):**
  1. **Có cho phép huỷ đơn `PAID`** nếu sự kiện của đơn có `rescheduled == true` **và** sự kiện chưa diễn ra (`eventDate >= TODAY`).
  2. **Số tiền hoàn (`refundAmount`):** Hoàn **100% số tiền thực thu** (`refundAmount = order.finalAmount`). Trạng thái đơn chuyển thành `CANCELLED`, giải phóng toàn bộ số vé đang giữ (`quantity`).
  3. **Điều kiện 3 ngày:** **Không giữ điều kiện `eventDate - TODAY >= 3`** đối với đơn `PAID` của sự kiện đổi giờ (chỉ yêu cầu `eventDate >= TODAY`; nếu `eventDate < TODAY` thì từ chối với `409`). Đối với đơn `PENDING` (cả sự kiện thường lẫn đổi giờ), vẫn áp dụng đúng quy tắc mục 4.1 (`eventDate - TODAY >= 3`).
- **Lý do (Rationale):** Việc đổi giờ diễn ra sau khi mở bán là thay đổi đơn phương từ ban tổ chức, nên khách hàng đã thanh toán cần được quyền hoàn vé toàn phần (`finalAmount`) trước khi sự kiện bắt đầu mà không bị ràng buộc bởi hạn chót 3 ngày vốn áp dụng cho trường hợp khách tự huỷ đơn chưa thanh toán. Đồng thời, đơn sau khi chuyển sang `CANCELLED` sẽ không giữ chỗ và không được tính vào doanh thu thực tế trên báo cáo bán vé.
- **Ca kiểm (Verification Case):**
  - Với `TODAY = 2026-12-19`, đơn `#3` (sự kiện `#2 - Jazz by the Lake`, `rescheduled = true`, `eventDate = 2026-12-26`, `status = PAID`, `finalAmount = 800000`): gọi `POST /api/orders/3/cancel` → HTTP `200`, `order.status = "CANCELLED"`, `order.refundAmount = 800000`, giải phóng 2 vé `STANDARD` của sự kiện `#2`.
  - Ngược lại, đơn `#6` (sự kiện `#3`, `rescheduled = false`, `status = PAID`): gọi `POST /api/orders/6/cancel` → HTTP `409`.

## 3. Out of Scope (Phạm vi không làm)
- No authentication, user accounts, or role management.
- No creating/editing/deleting events via API or UI.
- No partial cancellation of tickets in an order (only full-order cancellation).
- No discount codes other than `TIX10`.
- No modification to `database/init.sql`, `sample-agent.diff`, or `EVENTTIX_TODAY` in `.env`.
