# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 11
- **Họ và tên:**
- **Lớp:**
- **Link repository GitHub:** https://github.com/minh-duy2608/HN-KS24-CNTT3_AIDD_Hackathon01
- **Hệ điều hành:** Windows 11
- **Phiên bản Java, Node.js:** OpenJDK 17.0.21.1 LTS (`ms-17.0.21.1`), Node.js v22.18.0 (npm 10.9.3)

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về hoàn vé khi sự kiện đổi giờ (mục 4.3):

```text
- Tệp quy ước dự án cho agent: AGENTS.md
- Tài liệu đặc tả (gồm trường hợp biên và phạm vi không làm): docs/spec.md
- Tài liệu kế hoạch chia bước có cách kiểm: docs/plan.md
- Quyết định mục 4.3 (huỷ đơn PAID của sự kiện đổi giờ): docs/spec.md — Mục "2.4 Self-Decided Rule — Cancelling PAID Orders of Rescheduled Events (Section 4.3)"
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Phân trang, lọc loại vé, huỷ đơn)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: trang cuối với `size=5`, `page=0`, loại vé sai, huỷ đơn còn dưới 3 ngày, huỷ đơn không tồn tại).

```shell
# 1. Trang cuối với size=5
GET http://localhost:8080/api/orders?page=5&size=5
# 2. Trang vượt tổng số trang
GET http://localhost:8080/api/orders?page=6&size=5
# 3. Tham số page/size sai
GET http://localhost:8080/api/orders?page=0
GET http://localhost:8080/api/orders?size=51
# 4. Lọc kết hợp ticketType + status
GET http://localhost:8080/api/orders?ticketType=VIP&status=PAID
# 5. Loại vé sai
GET http://localhost:8080/api/orders?ticketType=GOLD
# 6. Huỷ đơn hợp lệ (#1, sự kiện 2026-12-22, còn 3 ngày) và các ca lỗi huỷ (#5, #6, #12, #999)
POST http://localhost:8080/api/orders/1/cancel
POST http://localhost:8080/api/orders/5/cancel
POST http://localhost:8080/api/orders/6/cancel
POST http://localhost:8080/api/orders/12/cancel
POST http://localhost:8080/api/orders/999/cancel
# Giao diện React (http://localhost:5173): chọn "Số đơn mỗi trang" = 5, chuyển tới trang 5; chọn lọc "Đã thanh toán" + "VIP".
```

```text
GET /api/orders?page=5&size=5 -> HTTP 200 | page=5, totalPages=5, totalItems=22, orders=[#21, #22]
GET /api/orders?page=6&size=5 -> HTTP 200 | page=6, totalPages=5, orders=[]
GET /api/orders?page=0 -> HTTP 400 | {"error":"page must be between 1 and 2147483647"}
GET /api/orders?size=51 -> HTTP 400 | {"error":"size must be between 1 and 50"}
GET /api/orders?ticketType=VIP&status=PAID -> HTTP 200 | totalItems=4, orders=[#10, #14, #15, #17]
GET /api/orders?ticketType=GOLD -> HTTP 400 | {"error":"ticketType must be STANDARD or VIP"}
POST /api/orders/1/cancel -> HTTP 200 | order.status=CANCELLED (dòng dữ liệu trong MySQL vẫn giữ nguyên với status='CANCELLED')
POST /api/orders/5/cancel -> HTTP 409 | {"error":"Orders can only be cancelled at least 3 days before the event"}
POST /api/orders/6/cancel -> HTTP 409 | {"error":"Paid orders can only be cancelled if the event was rescheduled"}
POST /api/orders/12/cancel -> HTTP 409 | {"error":"Order is already cancelled"}
POST /api/orders/999/cancel -> HTTP 404 | {"error":"Order not found"}
UI React: lọc VIP + Đã thanh toán hiển thị đúng 4 đơn (#10, #14, #15, #17); size=5 hiển thị 5 trang và trang cuối có #21, #22.
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Thêm vé và lịch sử)

Ghi các ca: thêm 1–2 vé, thêm từ 3 vé, vượt sức chứa, vừa đủ sức chứa, thêm vé lần 3, số vé thêm sai, sự kiện diễn ra hôm nay, xem lịch sử.

```shell
# 1. Số vé thêm sai (0 và 2.5) và đơn không tồn tại
POST http://localhost:8080/api/orders/7/add-tickets {"addedTickets":0}
POST http://localhost:8080/api/orders/7/add-tickets {"addedTickets":2.5}
POST http://localhost:8080/api/orders/999/add-tickets {"addedTickets":1}
# 2. Sự kiện hôm nay (#19), đã qua (#11), quá 2 lần (#9), đã PAID (#14)
POST http://localhost:8080/api/orders/19/add-tickets {"addedTickets":1}
POST http://localhost:8080/api/orders/11/add-tickets {"addedTickets":1}
POST http://localhost:8080/api/orders/9/add-tickets {"addedTickets":1}
POST http://localhost:8080/api/orders/14/add-tickets {"addedTickets":1}
# 3. Vượt sức chứa vs vừa đủ sức chứa (#8 VIP sự kiện 5: sức chứa 6, đang giữ #8(3)+#14(2)=5)
POST http://localhost:8080/api/orders/8/add-tickets {"addedTickets":2}
POST http://localhost:8080/api/orders/8/add-tickets {"addedTickets":1}
# 4. Thêm từ 3 vé (#7 +4 vé), thêm 1-2 vé (#7 +2 vé), thêm lần 3 (#7 +1 vé) & xem lịch sử
POST http://localhost:8080/api/orders/7/add-tickets {"addedTickets":4}
POST http://localhost:8080/api/orders/7/add-tickets {"addedTickets":2}
POST http://localhost:8080/api/orders/7/add-tickets {"addedTickets":1}
GET http://localhost:8080/api/orders/7
# MySQL check: SELECT * FROM ticket_additions;
# UI React: bấm "Lịch sử" ở đơn #7, tải lại trang (F5) rồi bấm "Lịch sử" lại.
```

```text
POST /api/orders/7/add-tickets (0) -> HTTP 400 | {"error":"addedTickets must be a whole number from 1 to 6"}
POST /api/orders/7/add-tickets (2.5) -> HTTP 400 | {"error":"addedTickets must be a whole number from 1 to 6"}
POST /api/orders/999/add-tickets (1) -> HTTP 404 | {"error":"Order not found"}
POST /api/orders/19/add-tickets (1) -> HTTP 409 | {"error":"Cannot add tickets on or after the event date"}
POST /api/orders/11/add-tickets (1) -> HTTP 409 | {"error":"Cannot add tickets on or after the event date"}
POST /api/orders/9/add-tickets (1) -> HTTP 409 | {"error":"Tickets can be added at most 2 times per order"}
POST /api/orders/14/add-tickets (1) -> HTTP 409 | {"error":"Only PENDING orders can add tickets"}
POST /api/orders/8/add-tickets (2) -> HTTP 409 | {"error":"Not enough VIP seats left for this event"}
POST /api/orders/8/add-tickets (1) -> HTTP 200 | fee=1200000, quantity=4, addCount=1
POST /api/orders/7/add-tickets (4) -> HTTP 200 | fee=1850000, quantity=10, addedFee=1850000, history.length=1
POST /api/orders/7/add-tickets (2) -> HTTP 200 | fee=1000000, quantity=12, addedFee=2850000, history.length=2
POST /api/orders/7/add-tickets (1) -> HTTP 409 | {"error":"Tickets can be added at most 2 times per order"}
GET /api/orders/7 -> HTTP 200 | history có 2 bản ghi (6->10 phí 1.850.000; 10->12 phí 1.000.000)
MySQL ticket_additions: 3 dòng (id=1 order_id=8 +1 fee=1200000; id=2 order_id=7 +4 fee=1850000; id=3 order_id=7 +2 fee=1000000).
UI React: Sau khi F5 tải lại trang, bấm "Lịch sử" ở đơn #7 vẫn hiển thị đủ 2 dòng lịch sử thêm vé từ MySQL.
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Thanh toán và báo cáo)

Ghi các ca: thanh toán không mã, dùng `TIX10`, giảm chạm mức tối đa, mã sai, `TIX10` cho đơn 1 vé, thanh toán đơn đã huỷ, huỷ đơn của sự kiện đổi giờ (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

```shell
# 1. Ca lỗi thanh toán: không tồn tại (#999), sự kiện đã qua (#11), đơn đã huỷ (#12), sai hoa thường ("tix10"), TIX10 đơn 1 vé (#13)
POST http://localhost:8080/api/orders/999/pay {}
POST http://localhost:8080/api/orders/11/pay {}
POST http://localhost:8080/api/orders/12/pay {}
POST http://localhost:8080/api/orders/13/pay {"discountCode":"tix10"}
POST http://localhost:8080/api/orders/13/pay {"discountCode":"TIX10"}
# 2. Thanh toán thành công: không mã đúng ngày TODAY (#19), TIX10 10% (#20), TIX10 chạm trần 150.000 (#7 sau khi thêm vé)
POST http://localhost:8080/api/orders/19/pay {}
POST http://localhost:8080/api/orders/20/pay {"discountCode":"TIX10"}
POST http://localhost:8080/api/orders/7/pay {"discountCode":"TIX10"}
# 3. Chặn thao tác sau khi đã PAID (#7)
POST http://localhost:8080/api/orders/7/pay {}
POST http://localhost:8080/api/orders/7/add-tickets {"addedTickets":1}
POST http://localhost:8080/api/orders/7/cancel
# 4. Huỷ đơn PAID của sự kiện đổi giờ (#3, event #2 rescheduled=1, finalAmount=800.000)
POST http://localhost:8080/api/orders/3/cancel
# 5. Báo cáo bán vé: sai tham số và khoảng ngày hợp lệ
GET http://localhost:8080/api/reports/sales?from=2026-12-20&to=2026-12-10
GET http://localhost:8080/api/reports/sales?from=2026-02-30&to=2026-12-19
GET http://localhost:8080/api/reports/sales?from=2026-12-10
GET http://localhost:8080/api/reports/sales?from=2026-12-11&to=2026-12-18
# UI React: thanh toán đơn #2 không mã qua modal "Thanh toán", xem báo cáo 2026-12-11 đến 2026-12-18.
```

```text
POST /api/orders/999/pay -> HTTP 404 | {"error":"Order not found"}
POST /api/orders/11/pay -> HTTP 409 | {"error":"Cannot pay for an event that is already over"}
POST /api/orders/12/pay -> HTTP 409 | {"error":"Only PENDING orders can be paid"}
POST /api/orders/13/pay ("tix10") -> HTTP 400 | {"error":"Invalid discount code"}
POST /api/orders/13/pay ("TIX10") -> HTTP 400 | {"error":"Discount code TIX10 requires at least 2 tickets"}
POST /api/orders/19/pay -> HTTP 200 | finalAmount=300000, paidDate=2026-12-19, status=PAID
POST /api/orders/20/pay ("TIX10") -> HTTP 200 | discount=80000, finalAmount=720000, status=PAID
POST /api/orders/7/pay ("TIX10") -> HTTP 200 | discount=150000, finalAmount=5700000, status=PAID
POST /api/orders/7/pay (lần 2) -> HTTP 409 | {"error":"Only PENDING orders can be paid"}
POST /api/orders/7/add-tickets -> HTTP 409 | {"error":"Only PENDING orders can add tickets"}
POST /api/orders/7/cancel -> HTTP 409 | {"error":"Paid orders can only be cancelled if the event was rescheduled"}
POST /api/orders/3/cancel -> HTTP 200 | status=CANCELLED, refundAmount=800000
GET /api/reports/sales?from=2026-12-20&to=2026-12-10 -> HTTP 400 | {"error":"from date must not be after to date"}
GET /api/reports/sales?from=2026-02-30&to=2026-12-19 -> HTTP 400 | {"error":"from must be a valid YYYY-MM-DD date"}
GET /api/reports/sales?from=2026-12-10 -> HTTP 400 | {"error":"to date is required (YYYY-MM-DD)"}
GET /api/reports/sales?from=2026-12-11&to=2026-12-18 -> HTTP 200 | {"from":"2026-12-11","to":"2026-12-18","paidOrders":6,"discountedOrders":4,"discountRatePercent":67,"totalRevenue":7985000} (đơn #3 đã huỷ không tính vào báo cáo)
UI React: thanh toán đơn #2 thành công ("Đã thanh toán đơn #2 · Thực thu: 1.400.000 VND"); báo cáo 2026-12-11..2026-12-18 hiển thị 6 đơn, 4 đơn dùng mã, 67%, 7.985.000 VND.
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `TicketOrderService.java` (`listOrders`): `int totalPages = (int) Math.ceil(totalItems / size);` | `totalItems` và `size` đều là `int` nên phép chia `totalItems / size` thực hiện chia nguyên trong Java trước khi gọi `Math.ceil`. Với 22 đơn mẫu và `size=5`, `22 / 5 = 4` nên `totalPages` trả về `4` thay vì `5` (và `size=10` trả về `2` thay vì `3`). Trên giao diện React, nút `Trang sau` bị khoá ở trang 4 nên nhân viên không tới được trang 5 để xem đơn `#21`, `#22`. | Ép kiểu `double` trước khi chia: `int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size);` |
| 2 | `TicketOrderService.java` (`cancelOrder`): `TicketOrder order = orderRepository.findById(orderId).get();` | Khi gọi `POST /api/orders/{id}/cancel` với ID không tồn tại (VD `POST /api/orders/999/cancel`, dữ liệu mẫu chỉ có `#1`–`#22`), `Optional.get()` ném `NoSuchElementException`. Ngoại lệ không được `GlobalExceptionHandler` xử lý nên API trả `500 Internal Server Error` thay vì `404` dạng `{ "error": "..." }`. | Dùng `findOrder(orderId)` (gọi `.orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"))`). |
| 3 | `TicketOrderService.java` (`addTickets`): `int fee = ticketPrice * addedTickets; if (addedTickets > FULL_PRICE_ADDED_TICKETS) { fee -= ticketPrice * ADDED_TICKET_DISCOUNT_PERCENT / 100; }` | Chỉ trừ giảm giá 15% đúng **1 lần** cho 1 vé thay vì giảm cho **từng vé từ vé thứ 3 trở đi** (`addedTickets - 2` vé). VD đơn `#7` (`STANDARD`, giá `500.000`) khi thêm `4` vé: code lỗi tính `2.000.000 - 75.000 = 1.925.000` VND, thu dư `75.000` VND so với mức đúng `2 × 500.000 + 2 × 425.000 = 1.850.000` VND. | Tính `fullPriceCount = Math.min(addedTickets, 2)`, `discountedCount = addedTickets - fullPriceCount`, `discountedUnitPrice = (int) Math.round(ticketPrice * 85.0 / 100.0)`, rồi `fee = fullPriceCount * ticketPrice + discountedCount * discountedUnitPrice`. |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
git log --oneline:
afb69dd fix(frontend): silence favicon 404 console noise
e76b207 feat(frontend): add ticketType filter, cancel, add-tickets/history, payment, and sales report UI
2d5b42f feat(backend): implement order filtering, pagination, cancel, add-tickets, payment, and sales report
f40eeda docs: add agent conventions, specification, and implementation plan
a62bcfb chore: initial starter-kit
(và commit cuối: docs: complete submission.md with verification evidence)

git diff --stat a62bcfb HEAD (trước commit submission.md):
 AGENTS.md                                          |  25 ++
 docs/plan.md                                       |  42 +++
 docs/spec.md                                       |  83 +++++
 .../com/eventtix/controller/ReportController.java  |  25 ++
 .../eventtix/controller/TicketOrderController.java |  34 +-
 .../java/com/eventtix/dto/AddTicketsRequest.java   |  15 +
 .../java/com/eventtix/dto/PayOrderRequest.java     |  13 +
 .../java/com/eventtix/dto/SalesReportResponse.java |  47 +++
 .../eventtix/exception/GlobalExceptionHandler.java |  14 +
 .../java/com/eventtix/model/TicketAddition.java    |  51 +++
 .../repository/TicketAdditionRepository.java       |   9 +
 .../eventtix/repository/TicketOrderRepository.java |   3 +
 .../com/eventtix/service/TicketOrderService.java   | 227 +++++++++++-
 .../java/com/eventtix/TicketOrderServiceTest.java  | 333 +++++++++++++++++
 eventtix-orders/frontend/index.html                |   1 +
 eventtix-orders/frontend/src/App.jsx               | 393 +++++++++++++++++++--
 eventtix-orders/frontend/src/api/ordersApi.js      |  42 ++-
 eventtix-orders/frontend/src/styles.css            |  46 ++-
 18 files changed, 1361 insertions(+), 42 deletions(-)

git status:
nothing to commit, working tree clean (không commit .env, backend/build/, backend/.gradle/, frontend/node_modules/, frontend/dist/)

npm run build (trong eventtix-orders/frontend/):
vite v5.4.21 building for production...
✓ 32 modules transformed.
dist/index.html                   0.46 kB │ gzip:  0.30 kB
dist/assets/index-DQBM97Na.css    2.01 kB │ gzip:  0.81 kB
dist/assets/index-BLt09Tt5.js   154.52 kB │ gzip: 49.23 kB
✓ built in 655ms

Nhận xét phạm vi sửa: Không có tệp nào bị sửa ngoài phạm vi yêu cầu; database/init.sql, sample-agent.diff và giá trị EVENTTIX_TODAY trong .env được giữ nguyên bản.
```
