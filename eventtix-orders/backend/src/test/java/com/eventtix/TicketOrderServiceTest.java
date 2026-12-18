package com.eventtix;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.eventtix.controller.ReportController;
import com.eventtix.controller.TicketOrderController;
import com.eventtix.dto.SalesReportResponse;
import com.eventtix.exception.ApiException;
import com.eventtix.exception.GlobalExceptionHandler;
import com.eventtix.model.Event;
import com.eventtix.model.OrderStatus;
import com.eventtix.model.TicketAddition;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import com.eventtix.repository.EventRepository;
import com.eventtix.repository.TicketAdditionRepository;
import com.eventtix.repository.TicketOrderRepository;
import com.eventtix.service.TicketOrderService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class TicketOrderServiceTest {
  @Mock
  private TicketOrderRepository orderRepository;
  @Mock
  private EventRepository eventRepository;
  @Mock
  private TicketAdditionRepository additionRepository;

  private TicketOrderService service;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    service = new TicketOrderService(orderRepository, eventRepository, additionRepository, "2026-12-19");
    mockMvc = MockMvcBuilders.standaloneSetup(new TicketOrderController(service), new ReportController(service))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  private Event makeEvent(
      long id,
      String name,
      String date,
      int standardPrice,
      int vipPrice,
      int standardCapacity,
      int vipCapacity,
      boolean rescheduled) {
    Event event = new Event();
    event.setId(id);
    event.setName(name);
    event.setEventDate(LocalDate.parse(date));
    event.setStartTime("19:30");
    event.setStandardPrice(standardPrice);
    event.setVipPrice(vipPrice);
    event.setStandardCapacity(standardCapacity);
    event.setVipCapacity(vipCapacity);
    event.setRescheduled(rescheduled);
    return event;
  }

  private TicketOrder makeOrder(
      long id,
      Event event,
      TicketType type,
      int quantity,
      int ticketAmount,
      OrderStatus status) {
    TicketOrder order = new TicketOrder();
    order.setId(id);
    order.setEvent(event);
    order.setCustomerName("Customer " + id);
    order.setTicketType(type);
    order.setQuantity(quantity);
    order.setTicketAmount(ticketAmount);
    order.setStatus(status);
    return order;
  }

  @Test
  void listOrdersPaginationAndFiltering() {
    Event ev = makeEvent(1, "Event 1", "2026-12-22", 300_000, 700_000, 20, 6, false);
    List<TicketOrder> all = new ArrayList<>();
    for (int i = 1; i <= 22; i++) {
      TicketType type = i % 2 == 0 ? TicketType.VIP : TicketType.STANDARD;
      OrderStatus st = i % 3 == 0 ? OrderStatus.PAID : OrderStatus.PENDING;
      all.add(makeOrder(i, ev, type, 1, 300_000, st));
    }
    when(orderRepository.findAllByOrderByIdAsc()).thenReturn(all);

    Map<String, Object> page5 = service.listOrders(null, null, "5", "5");
    assertEquals(5, page5.get("page"));
    assertEquals(5, page5.get("totalPages"));
    assertEquals(22, page5.get("totalItems"));
    @SuppressWarnings("unchecked")
    List<TicketOrder> orders5 = (List<TicketOrder>) page5.get("orders");
    assertEquals(2, orders5.size());
    assertEquals(21L, orders5.get(0).getId());
    assertEquals(22L, orders5.get(1).getId());

    Map<String, Object> page6 = service.listOrders(null, null, "6", "5");
    assertEquals(6, page6.get("page"));
    assertEquals(5, page6.get("totalPages"));
    assertTrue(((List<?>) page6.get("orders")).isEmpty());

    Map<String, Object> filtered = service.listOrders("PAID", "VIP", "1", "10");
    assertEquals(3, filtered.get("totalItems"));
    assertEquals(1, filtered.get("totalPages"));
  }

  @Test
  void listOrdersInvalidParamsReturn400() throws Exception {
    mockMvc.perform(get("/api/orders?page=0"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
    mockMvc.perform(get("/api/orders?page=abc"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
    mockMvc.perform(get("/api/orders?size=51"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
    mockMvc.perform(get("/api/orders?size=0"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
    mockMvc.perform(get("/api/orders?ticketType=GOLD"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void cancelOrderRules() throws Exception {
    Event ev3Days = makeEvent(1, "Hanoi Indie", "2026-12-22", 300_000, 700_000, 20, 6, false);
    Event ev2Days = makeEvent(4, "Comedy", "2026-12-21", 200_000, 450_000, 12, 4, false);
    Event evRescheduledSoon = makeEvent(2, "Jazz", "2026-12-20", 400_000, 900_000, 15, 5, true);

    TicketOrder pending3Days = makeOrder(1, ev3Days, TicketType.STANDARD, 4, 1_200_000, OrderStatus.PENDING);
    TicketOrder pending2Days = makeOrder(5, ev2Days, TicketType.STANDARD, 3, 600_000, OrderStatus.PENDING);
    TicketOrder paidNormal = makeOrder(6, ev3Days, TicketType.STANDARD, 2, 600_000, OrderStatus.PAID);
    TicketOrder paidRescheduled = makeOrder(3, evRescheduledSoon, TicketType.STANDARD, 2, 800_000, OrderStatus.PAID);
    paidRescheduled.setFinalAmount(720_000);

    when(orderRepository.findById(1L)).thenReturn(Optional.of(pending3Days));
    when(orderRepository.findById(5L)).thenReturn(Optional.of(pending2Days));
    when(orderRepository.findById(6L)).thenReturn(Optional.of(paidNormal));
    when(orderRepository.findById(3L)).thenReturn(Optional.of(paidRescheduled));
    when(orderRepository.findById(999L)).thenReturn(Optional.empty());
    when(orderRepository.save(any(TicketOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    TicketOrder cancelled = service.cancelOrder(1L);
    assertEquals(OrderStatus.CANCELLED, cancelled.getStatus());

    ApiException ex2Days = assertThrows(ApiException.class, () -> service.cancelOrder(5L));
    assertEquals(HttpStatus.CONFLICT, ex2Days.getStatus());

    ApiException exPaidNormal = assertThrows(ApiException.class, () -> service.cancelOrder(6L));
    assertEquals(HttpStatus.CONFLICT, exPaidNormal.getStatus());

    TicketOrder refunded = service.cancelOrder(3L);
    assertEquals(OrderStatus.CANCELLED, refunded.getStatus());
    assertEquals(720_000, refunded.getRefundAmount());

    mockMvc.perform(post("/api/orders/999/cancel"))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void addTicketsFeeCapacityAndLimits() throws Exception {
    Event ev = makeEvent(5, "Countdown", "2026-12-31", 500_000, 1_200_000, 25, 6, false);
    TicketOrder stdOrder = makeOrder(7, ev, TicketType.STANDARD, 6, 3_000_000, OrderStatus.PENDING);
    TicketOrder vipOrder = makeOrder(8, ev, TicketType.VIP, 3, 3_600_000, OrderStatus.PENDING);
    TicketOrder vipPaid = makeOrder(14, ev, TicketType.VIP, 2, 2_400_000, OrderStatus.PAID);

    when(orderRepository.findById(7L)).thenReturn(Optional.of(stdOrder));
    when(orderRepository.findById(8L)).thenReturn(Optional.of(vipOrder));
    when(orderRepository.findByEventIdAndTicketTypeAndStatusIn(eq(5L), eq(TicketType.STANDARD), any()))
        .thenReturn(List.of(stdOrder));
    when(orderRepository.findByEventIdAndTicketTypeAndStatusIn(eq(5L), eq(TicketType.VIP), any()))
        .thenReturn(List.of(vipOrder, vipPaid));
    when(orderRepository.save(any(TicketOrder.class))).thenAnswer(inv -> inv.getArgument(0));
    when(additionRepository.save(any(TicketAddition.class))).thenAnswer(inv -> inv.getArgument(0));
    when(additionRepository.findByOrderIdOrderByIdAsc(7L)).thenReturn(List.of(new TicketAddition()));
    when(additionRepository.findByOrderIdOrderByIdAsc(8L)).thenReturn(List.of(new TicketAddition()));

    // 4 added tickets: 2 * 500,000 + 2 * 425,000 = 1,850,000
    Map<String, Object> res = service.addTickets(7L, JsonNodeFactory.instance.numberNode(4));
    assertEquals(1_850_000, res.get("fee"));
    assertEquals(10, stdOrder.getQuantity());
    assertEquals(1, stdOrder.getAddCount());
    assertEquals(1_850_000, stdOrder.getAddedFee());

    // VIP capacity = 6, currently held = 3 + 2 = 5. Adding 2 -> 409, adding 1 -> 200
    ApiException overCap = assertThrows(ApiException.class,
        () -> service.addTickets(8L, JsonNodeFactory.instance.numberNode(2)));
    assertEquals(HttpStatus.CONFLICT, overCap.getStatus());

    Map<String, Object> exactCap = service.addTickets(8L, JsonNodeFactory.instance.numberNode(1));
    assertEquals(1_200_000, exactCap.get("fee"));
    assertEquals(4, vipOrder.getQuantity());

    // 3rd add on stdOrder -> 409
    stdOrder.setAddCount(2);
    ApiException thirdAdd = assertThrows(ApiException.class,
        () -> service.addTickets(7L, JsonNodeFactory.instance.numberNode(1)));
    assertEquals(HttpStatus.CONFLICT, thirdAdd.getStatus());

    // Non-integer float 2.5 -> 400 via HTTP
    mockMvc.perform(post("/api/orders/7/add-tickets")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"addedTickets\": 2.5}"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }

  @Test
  void addTicketsTodayOrPastEventReturns409() {
    Event todayEv = makeEvent(3, "Startup Pitch", "2026-12-19", 150_000, 350_000, 30, 8, false);
    TicketOrder orderToday = makeOrder(19, todayEv, TicketType.STANDARD, 2, 300_000, OrderStatus.PENDING);
    when(orderRepository.findById(19L)).thenReturn(Optional.of(orderToday));

    ApiException ex = assertThrows(ApiException.class,
        () -> service.addTickets(19L, JsonNodeFactory.instance.numberNode(1)));
    assertEquals(HttpStatus.CONFLICT, ex.getStatus());
  }

  @Test
  void payOrderDiscountAndRules() throws Exception {
    Event todayEv = makeEvent(3, "Startup Pitch", "2026-12-19", 150_000, 350_000, 30, 8, false);
    Event futureEv = makeEvent(5, "Countdown", "2026-12-31", 500_000, 1_200_000, 25, 6, false);
    Event pastEv = makeEvent(6, "Workshop", "2026-12-17", 250_000, 600_000, 20, 5, false);

    TicketOrder order20 = makeOrder(20, futureEv, TicketType.STANDARD, 4, 400_000, OrderStatus.PENDING);
    order20.setAddedFee(400_000); // subtotal 800,000
    TicketOrder order7 = makeOrder(7, futureEv, TicketType.STANDARD, 6, 3_000_000, OrderStatus.PENDING);
    TicketOrder order13 = makeOrder(13, todayEv, TicketType.VIP, 1, 350_000, OrderStatus.PENDING);
    TicketOrder order11 = makeOrder(11, pastEv, TicketType.STANDARD, 3, 750_000, OrderStatus.PENDING);

    when(orderRepository.findById(20L)).thenReturn(Optional.of(order20));
    when(orderRepository.findById(7L)).thenReturn(Optional.of(order7));
    when(orderRepository.findById(13L)).thenReturn(Optional.of(order13));
    when(orderRepository.findById(11L)).thenReturn(Optional.of(order11));
    when(orderRepository.save(any(TicketOrder.class))).thenAnswer(inv -> inv.getArgument(0));

    // TIX10 10%
    TicketOrder paid20 = service.payOrder(20L, "TIX10");
    assertEquals(OrderStatus.PAID, paid20.getStatus());
    assertEquals(80_000, paid20.getDiscount());
    assertEquals(720_000, paid20.getFinalAmount());
    assertEquals(LocalDate.parse("2026-12-19"), paid20.getPaidDate());

    // TIX10 capped at 150,000
    TicketOrder paid7 = service.payOrder(7L, "TIX10");
    assertEquals(150_000, paid7.getDiscount());
    assertEquals(2_850_000, paid7.getFinalAmount());

    // Case-sensitive wrong code -> 400
    ApiException wrongCase = assertThrows(ApiException.class, () -> service.payOrder(13L, "tix10"));
    assertEquals(HttpStatus.BAD_REQUEST, wrongCase.getStatus());

    // TIX10 on 1 ticket -> 400
    ApiException oneTicket = assertThrows(ApiException.class, () -> service.payOrder(13L, "TIX10"));
    assertEquals(HttpStatus.BAD_REQUEST, oneTicket.getStatus());

    // Pay on TODAY with no code -> 200
    TicketOrder paid13 = service.payOrder(13L, "");
    assertEquals(OrderStatus.PAID, paid13.getStatus());
    assertEquals(350_000, paid13.getFinalAmount());

    // Pay on past event -> 409
    ApiException pastEx = assertThrows(ApiException.class, () -> service.payOrder(11L, null));
    assertEquals(HttpStatus.CONFLICT, pastEx.getStatus());

    // Double pay -> 409
    ApiException doublePay = assertThrows(ApiException.class, () -> service.payOrder(20L, null));
    assertEquals(HttpStatus.CONFLICT, doublePay.getStatus());
  }

  @Test
  void salesReportCalculationsAndValidation() throws Exception {
    Event ev = makeEvent(1, "E", "2026-12-22", 100_000, 200_000, 10, 5, false);
    TicketOrder o1 = makeOrder(1, ev, TicketType.STANDARD, 2, 200_000, OrderStatus.PAID);
    o1.setDiscount(20_000);
    o1.setFinalAmount(180_000);
    TicketOrder o2 = makeOrder(2, ev, TicketType.STANDARD, 2, 200_000, OrderStatus.PAID);
    o2.setDiscount(20_000);
    o2.setFinalAmount(180_000);
    TicketOrder o3 = makeOrder(3, ev, TicketType.STANDARD, 2, 200_000, OrderStatus.PAID);
    o3.setDiscount(0);
    o3.setFinalAmount(200_000);

    when(orderRepository.findByStatusAndPaidDateBetweenOrderByIdAsc(
        OrderStatus.PAID, LocalDate.parse("2026-12-10"), LocalDate.parse("2026-12-18")))
        .thenReturn(List.of(o1, o2, o3));

    SalesReportResponse report = service.getSalesReport("2026-12-10", "2026-12-18");
    assertEquals(3, report.getPaidOrders());
    assertEquals(2, report.getDiscountedOrders());
    assertEquals(67, report.getDiscountRatePercent());
    assertEquals(560_000L, report.getTotalRevenue());

    mockMvc.perform(get("/api/reports/sales?from=2026-02-30&to=2026-12-19"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
    mockMvc.perform(get("/api/reports/sales?from=2026-12-20&to=2026-12-10"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
    mockMvc.perform(get("/api/reports/sales?from=2026-12-10"))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.error").exists());
  }
}
