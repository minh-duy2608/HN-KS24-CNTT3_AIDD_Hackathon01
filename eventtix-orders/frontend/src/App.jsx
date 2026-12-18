import { useEffect, useState } from "react";
import {
  addTickets,
  cancelOrder,
  createOrder,
  fetchEvents,
  fetchHealth,
  fetchOrderDetail,
  fetchOrders,
  fetchSalesReport,
  payOrder,
} from "./api/ordersApi";

const INITIAL_FORM = {
  eventId: "1",
  customerName: "",
  ticketType: "STANDARD",
  quantity: "1",
};

const STATUS_LABELS = {
  PENDING: "Chờ thanh toán",
  PAID: "Đã thanh toán",
  CANCELLED: "Đã huỷ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;

export default function App() {
  const [today, setToday] = useState("...");
  const [events, setEvents] = useState([]);
  const [orders, setOrders] = useState([]);
  const [paging, setPaging] = useState({ page: 1, totalPages: 0, totalItems: 0 });
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", ticketType: "", page: 1, size: 10 });
  const [banner, setBanner] = useState(null);

  const [addModal, setAddModal] = useState(null);
  const [addedTicketsInput, setAddedTicketsInput] = useState("1");

  const [payModal, setPayModal] = useState(null);
  const [discountCodeInput, setDiscountCodeInput] = useState("");

  const [historyDetail, setHistoryDetail] = useState(null);

  const [reportRange, setReportRange] = useState({ from: "2026-12-09", to: "2026-12-19" });
  const [report, setReport] = useState(null);

  async function refreshList(nextFilters = filters) {
    try {
      const [healthData, ordersData] = await Promise.all([fetchHealth(), fetchOrders(nextFilters)]);
      setToday(healthData.today);
      setOrders(ordersData.orders);
      setPaging({ page: ordersData.page, totalPages: ordersData.totalPages, totalItems: ordersData.totalItems });
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function refreshReport(range = reportRange) {
    try {
      const data = await fetchSalesReport(range);
      setReport(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  useEffect(() => {
    refreshList();
    fetchEvents()
      .then((data) => setEvents(data.events))
      .catch((err) => setBanner({ type: "err", text: err.message }));
    refreshReport();
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createOrder({ ...form, eventId: Number(form.eventId), quantity: Number(form.quantity) });
      setBanner({ type: "ok", text: `Đã tạo đơn #${data.order.id}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filters, [field]: value, page: field === "page" ? value : 1 };
    setFilters(next);
    refreshList(next);
  }

  async function handleCancel(order) {
    try {
      const data = await cancelOrder(order.id);
      const refunded = data.order.refundAmount || 0;
      const suffix = refunded > 0 ? ` · Hoàn tiền: ${money(refunded)}` : "";
      setBanner({ type: "ok", text: `Đã huỷ đơn #${order.id}${suffix}` });
      await refreshList();
      if (report) {
        await refreshReport();
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openAddModal(order) {
    setAddModal(order);
    setAddedTicketsInput("1");
  }

  async function handleAddTicketsSubmit(event) {
    event.preventDefault();
    if (!addModal) return;
    try {
      const count = Number(addedTicketsInput);
      const data = await addTickets(addModal.id, count);
      setBanner({
        type: "ok",
        text: `Đã thêm ${count} vé cho đơn #${addModal.id} · Phí thêm: ${money(data.fee)}`,
      });
      setAddModal(null);
      setHistoryDetail({ order: data.order, history: data.history });
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function openPayModal(order) {
    setPayModal(order);
    setDiscountCodeInput("");
  }

  async function handlePaySubmit(event) {
    event.preventDefault();
    if (!payModal) return;
    try {
      const data = await payOrder(payModal.id, discountCodeInput);
      const paid = data.order;
      setBanner({
        type: "ok",
        text: `Đã thanh toán đơn #${paid.id} · Thực thu: ${money(paid.finalAmount)}`,
      });
      setPayModal(null);
      await refreshList();
      await refreshReport();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleShowHistory(orderId) {
    try {
      const data = await fetchOrderDetail(orderId);
      setHistoryDetail(data);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function handleReportSubmit(event) {
    event.preventDefault();
    await refreshReport(reportRange);
  }

  return (
    <div>
      <h1>EventTix</h1>
      <div className="meta">Quản lý đơn vé sự kiện · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo đơn vé</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.eventId} onChange={(e) => setForm({ ...form, eventId: e.target.value })}>
            {events.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name} ({item.eventDate})
              </option>
            ))}
          </select>
          <input
            placeholder="Tên khách"
            value={form.customerName}
            onChange={(e) => setForm({ ...form, customerName: e.target.value })}
          />
          <span />
          <select value={form.ticketType} onChange={(e) => setForm({ ...form, ticketType: e.target.value })}>
            <option value="STANDARD">STANDARD</option>
            <option value="VIP">VIP</option>
          </select>
          <label>
            Số vé{" "}
            <input
              type="number"
              min="1"
              max="6"
              value={form.quantity}
              onChange={(e) => setForm({ ...form, quantity: e.target.value })}
            />
          </label>
          <button type="submit">Tạo đơn</button>
        </form>
      </div>

      <div className="card">
        <h3>Báo cáo bán vé theo ngày thanh toán</h3>
        <form className="filter-row report-form" onSubmit={handleReportSubmit}>
          <label>
            Từ ngày{" "}
            <input
              type="date"
              value={reportRange.from}
              onChange={(e) => setReportRange({ ...reportRange, from: e.target.value })}
            />
          </label>
          <label>
            Đến ngày{" "}
            <input
              type="date"
              value={reportRange.to}
              onChange={(e) => setReportRange({ ...reportRange, to: e.target.value })}
            />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {report && (
          <div className="report-grid">
            <div className="metric">
              <div className="metric-label">Số đơn đã thanh toán</div>
              <div className="metric-value">{report.paidOrders}</div>
            </div>
            <div className="metric">
              <div className="metric-label">Đơn dùng mã giảm giá</div>
              <div className="metric-value">{report.discountedOrders}</div>
            </div>
            <div className="metric">
              <div className="metric-label">Tỷ lệ dùng mã</div>
              <div className="metric-value">{report.discountRatePercent}%</div>
            </div>
            <div className="metric">
              <div className="metric-label">Doanh thu</div>
              <div className="metric-value">{money(report.totalRevenue)}</div>
            </div>
          </div>
        )}
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
          <select value={filters.ticketType} onChange={(e) => changeFilter("ticketType", e.target.value)}>
            <option value="">Tất cả loại vé</option>
            <option value="STANDARD">STANDARD</option>
            <option value="VIP">VIP</option>
          </select>
          <label>
            Số đơn mỗi trang{" "}
            <select value={filters.size} onChange={(e) => changeFilter("size", Number(e.target.value))}>
              <option value={5}>5</option>
              <option value={10}>10</option>
              <option value={20}>20</option>
              <option value={50}>50</option>
            </select>
          </label>
        </div>
        <div className="table-wrap">
          <table>
            <thead>
              <tr>
                <th>ID</th>
                <th>Sự kiện</th>
                <th>Ngày</th>
                <th>Khách</th>
                <th>Loại vé</th>
                <th>Số vé</th>
                <th>Tạm tính</th>
                <th>Thanh toán / Hoàn</th>
                <th>Trạng thái</th>
                <th>Thao tác</th>
              </tr>
            </thead>
            <tbody>
              {orders.length === 0 ? (
                <tr>
                  <td colSpan="10" className="empty-cell">
                    Không có đơn nào trên trang này.
                  </td>
                </tr>
              ) : (
                orders.map((order) => {
                  const canCancel =
                    order.status === "PENDING" || (order.status === "PAID" && Boolean(order.event?.rescheduled));
                  const isPending = order.status === "PENDING";
                  return (
                    <tr key={order.id}>
                      <td>{order.id}</td>
                      <td>
                        {order.event?.name}
                        {order.event?.rescheduled && <span className="badge">Đổi giờ</span>}
                      </td>
                      <td>{order.event?.eventDate}</td>
                      <td>{order.customerName}</td>
                      <td>{order.ticketType}</td>
                      <td>
                        {order.quantity}
                        {order.addCount > 0 && <div className="subtext">+{order.addCount} lần thêm</div>}
                      </td>
                      <td>{money(order.ticketAmount + order.addedFee)}</td>
                      <td>
                        {order.status === "PAID" ? (
                          <div>
                            <div>{money(order.finalAmount)}</div>
                            <div className="subtext">
                              {order.discount > 0
                                ? `Giảm ${money(order.discount)} (${order.discountCode})`
                                : "Không mã"}
                              {order.paidDate ? ` · ${order.paidDate}` : ""}
                            </div>
                          </div>
                        ) : order.refundAmount > 0 ? (
                          <div className="subtext">Hoàn: {money(order.refundAmount)}</div>
                        ) : (
                          "—"
                        )}
                      </td>
                      <td>{STATUS_LABELS[order.status] || order.status}</td>
                      <td>
                        <div className="actions">
                          <button type="button" disabled={!isPending} onClick={() => openAddModal(order)}>
                            Thêm vé
                          </button>
                          <button type="button" disabled={!isPending} onClick={() => openPayModal(order)}>
                            Thanh toán
                          </button>
                          <button
                            type="button"
                            className="danger"
                            disabled={!canCancel}
                            onClick={() => handleCancel(order)}
                          >
                            Huỷ
                          </button>
                          <button type="button" className="secondary" onClick={() => handleShowHistory(order.id)}>
                            Lịch sử
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
        <div className="filter-row pager">
          <button
            className="secondary"
            disabled={paging.page <= 1}
            onClick={() => changeFilter("page", paging.page - 1)}
          >
            Trang trước
          </button>
          <span>
            Trang {paging.page}/{paging.totalPages} · {paging.totalItems} đơn
          </span>
          <button
            className="secondary"
            disabled={paging.totalPages === 0 || paging.page >= paging.totalPages}
            onClick={() => changeFilter("page", paging.page + 1)}
          >
            Trang sau
          </button>
        </div>
      </div>

      {addModal && (
        <div className="card highlight-card">
          <h3>
            Thêm vé cho đơn #{addModal.id} ({addModal.customerName})
          </h3>
          <p className="subtext">
            Sự kiện: {addModal.event?.name} ({addModal.event?.eventDate}) · Loại vé: {addModal.ticketType} · Số vé hiện
            tại: {addModal.quantity} · Đã thêm: {addModal.addCount}/2 lần
          </p>
          <form className="filter-row" onSubmit={handleAddTicketsSubmit}>
            <label>
              Số vé thêm (1–6){" "}
              <input
                type="number"
                value={addedTicketsInput}
                onChange={(e) => setAddedTicketsInput(e.target.value)}
              />
            </label>
            <button type="submit">Xác nhận thêm vé</button>
            <button type="button" className="secondary" onClick={() => setAddModal(null)}>
              Đóng
            </button>
          </form>
        </div>
      )}

      {payModal && (
        <div className="card highlight-card">
          <h3>
            Thanh toán đơn #{payModal.id} ({payModal.customerName})
          </h3>
          <p className="subtext">
            Số vé: {payModal.quantity} · Tiền vé: {money(payModal.ticketAmount)} · Tiền vé thêm:{" "}
            {money(payModal.addedFee)} · Tạm tính: {money(payModal.ticketAmount + payModal.addedFee)}
          </p>
          <form className="filter-row" onSubmit={handlePaySubmit}>
            <label>
              Mã giảm giá{" "}
              <input
                placeholder="TIX10 (tuỳ chọn)"
                value={discountCodeInput}
                onChange={(e) => setDiscountCodeInput(e.target.value)}
              />
            </label>
            <button type="submit">Xác nhận thanh toán</button>
            <button type="button" className="secondary" onClick={() => setPayModal(null)}>
              Đóng
            </button>
          </form>
        </div>
      )}

      {historyDetail && (
        <div className="card highlight-card">
          <div className="history-header">
            <h3>
              Lịch sử thêm vé – Đơn #{historyDetail.order.id} ({historyDetail.order.customerName})
            </h3>
            <button type="button" className="secondary" onClick={() => setHistoryDetail(null)}>
              Đóng
            </button>
          </div>
          <p className="subtext">
            Số lần đã thêm: {historyDetail.order.addCount}/2 · Tổng tiền vé thêm:{" "}
            {money(historyDetail.order.addedFee)}
          </p>
          {historyDetail.history.length === 0 ? (
            <p className="subtext">
              {historyDetail.order.addCount > 0
                ? "Đơn dữ liệu mẫu có sẵn số lần thêm vé; các lần thêm vé mới thực hiện trên hệ thống sẽ được lưu chi tiết tại đây."
                : "Đơn này chưa có lịch sử thêm vé nào."}
            </p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Lần</th>
                  <th>Ngày thêm</th>
                  <th>Số vé trước</th>
                  <th>Số vé thêm</th>
                  <th>Số vé sau</th>
                  <th>Phí thêm</th>
                </tr>
              </thead>
              <tbody>
                {historyDetail.history.map((item, idx) => (
                  <tr key={item.id}>
                    <td>{idx + 1}</td>
                    <td>{item.createdAt}</td>
                    <td>{item.oldQuantity}</td>
                    <td>+{item.addedTickets}</td>
                    <td>{item.newQuantity}</td>
                    <td>{money(item.fee)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </div>
      )}
    </div>
  );
}
