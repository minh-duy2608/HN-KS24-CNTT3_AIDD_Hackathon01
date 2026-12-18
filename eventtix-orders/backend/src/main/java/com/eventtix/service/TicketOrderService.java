package com.eventtix.service;

import com.eventtix.dto.CreateOrderRequest;
import com.eventtix.dto.SalesReportResponse;
import com.eventtix.exception.ApiException;
import com.eventtix.model.Event;
import com.eventtix.model.OrderStatus;
import com.eventtix.model.TicketAddition;
import com.eventtix.model.TicketOrder;
import com.eventtix.model.TicketType;
import com.eventtix.repository.EventRepository;
import com.eventtix.repository.TicketAdditionRepository;
import com.eventtix.repository.TicketOrderRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TicketOrderService {
  public static final int MAX_TICKETS_PER_ORDER = 6;
  public static final int DEFAULT_PAGE_SIZE = 10;
  public static final int MAX_PAGE_SIZE = 50;
  public static final int MIN_DAYS_BEFORE_CANCEL = 3;
  public static final int MAX_ADDED_TICKETS = 6;
  public static final int MAX_ADD_COUNT = 2;
  public static final int FULL_PRICE_ADDED_TICKETS = 2;
  public static final int ADDED_TICKET_DISCOUNT_PERCENT = 15;
  public static final String DISCOUNT_CODE_TIX10 = "TIX10";
  public static final int TIX10_MIN_QUANTITY = 2;
  public static final int TIX10_DISCOUNT_PERCENT = 10;
  public static final int TIX10_MAX_DISCOUNT = 150_000;
  private static final List<OrderStatus> HOLDING_STATUSES = List.of(OrderStatus.PENDING, OrderStatus.PAID);

  private final TicketOrderRepository orderRepository;
  private final EventRepository eventRepository;
  private final TicketAdditionRepository additionRepository;
  private final String configuredToday;

  public TicketOrderService(
      TicketOrderRepository orderRepository,
      EventRepository eventRepository,
      TicketAdditionRepository additionRepository,
      @Value("${eventtix.today:2026-12-19}") String configuredToday) {
    this.orderRepository = orderRepository;
    this.eventRepository = eventRepository;
    this.additionRepository = additionRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  private int parseWholeNumber(String rawValue, String fieldName, int defaultValue, int minValue, int maxValue) {
    if (rawValue == null || rawValue.isBlank()) {
      return defaultValue;
    }
    if (!rawValue.matches("^\\d+$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a whole number");
    }
    int value = rawValue.length() > 9 ? Integer.MAX_VALUE : Integer.parseInt(rawValue);
    if (value < minValue || value > maxValue) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be between " + minValue + " and " + maxValue);
    }
    return value;
  }

  private LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || rawDate.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " date is required (YYYY-MM-DD)");
    }
    try {
      return LocalDate.parse(rawDate, DateTimeFormatter.ISO_LOCAL_DATE);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
  }

  private TicketType parseTicketType(String rawTicketType) {
    try {
      return TicketType.valueOf(rawTicketType);
    } catch (IllegalArgumentException | NullPointerException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "ticketType must be STANDARD or VIP");
    }
  }

  private TicketOrder findOrder(Long orderId) {
    return orderRepository.findById(orderId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Order not found"));
  }

  public List<Event> listEvents() {
    return eventRepository.findAllByOrderByIdAsc();
  }

  public Map<String, Object> listOrders(String statusFilter, String ticketTypeFilter, String rawPage, String rawSize) {
    OrderStatus status = null;
    if (statusFilter != null && !statusFilter.isBlank()) {
      try {
        status = OrderStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    TicketType ticketType = null;
    if (ticketTypeFilter != null && !ticketTypeFilter.isBlank()) {
      ticketType = parseTicketType(ticketTypeFilter);
    }
    int page = parseWholeNumber(rawPage, "page", 1, 1, Integer.MAX_VALUE);
    int size = parseWholeNumber(rawSize, "size", DEFAULT_PAGE_SIZE, 1, MAX_PAGE_SIZE);

    List<TicketOrder> orders = orderRepository.findAllByOrderByIdAsc();
    if (status != null) {
      final OrderStatus targetStatus = status;
      orders = orders.stream().filter(o -> o.getStatus() == targetStatus).toList();
    }
    if (ticketType != null) {
      final TicketType targetType = ticketType;
      orders = orders.stream().filter(o -> o.getTicketType() == targetType).toList();
    }

    int totalItems = orders.size();
    int totalPages = totalItems == 0 ? 0 : (int) Math.ceil((double) totalItems / size);
    long fromIndex = (long) (page - 1) * size;
    List<TicketOrder> pageItems = fromIndex >= totalItems
        ? List.of()
        : orders.subList((int) fromIndex, (int) Math.min(fromIndex + size, totalItems));

    Map<String, Object> result = new LinkedHashMap<>();
    result.put("orders", pageItems);
    result.put("page", page);
    result.put("size", size);
    result.put("totalItems", totalItems);
    result.put("totalPages", totalPages);
    return result;
  }

  public Map<String, Object> getOrderDetail(Long orderId) {
    TicketOrder order = findOrder(orderId);
    List<TicketAddition> history = additionRepository.findByOrderIdOrderByIdAsc(orderId);
    return Map.of("order", order, "history", history);
  }

  /** Tickets held by PENDING and PAID orders of one event and one ticket type. */
  private int countHeldTickets(Long eventId, TicketType ticketType) {
    return orderRepository.findByEventIdAndTicketTypeAndStatusIn(eventId, ticketType, HOLDING_STATUSES).stream()
        .mapToInt(TicketOrder::getQuantity)
        .sum();
  }

  public TicketOrder createOrder(CreateOrderRequest request) {
    if (request == null || request.getCustomerName() == null || request.getCustomerName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "customerName is required");
    }
    if (request.getEventId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "eventId is required");
    }
    TicketType ticketType = parseTicketType(request.getTicketType());
    Integer quantity = request.getQuantity();
    if (quantity == null || quantity < 1 || quantity > MAX_TICKETS_PER_ORDER) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "quantity must be a whole number from 1 to 6");
    }
    Event event = eventRepository.findById(request.getEventId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Event not found"));
    if (event.getEventDate().isBefore(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "The event is already over");
    }
    if (countHeldTickets(event.getId(), ticketType) + quantity > event.capacityFor(ticketType)) {
      throw new ApiException(HttpStatus.CONFLICT, "Not enough " + ticketType + " seats left for this event");
    }

    TicketOrder order = new TicketOrder();
    order.setEvent(event);
    order.setCustomerName(request.getCustomerName().trim());
    order.setTicketType(ticketType);
    order.setQuantity(quantity);
    order.setTicketAmount(quantity * event.priceFor(ticketType));
    order.setStatus(OrderStatus.PENDING);
    return orderRepository.save(order);
  }

  @Transactional
  public TicketOrder cancelOrder(Long orderId) {
    TicketOrder order = findOrder(orderId);
    Event event = order.getEvent();
    LocalDate today = getToday();

    if (order.getStatus() == OrderStatus.CANCELLED) {
      throw new ApiException(HttpStatus.CONFLICT, "Order is already cancelled");
    }
    if (order.getStatus() == OrderStatus.PAID) {
      if (!event.isRescheduled()) {
        throw new ApiException(HttpStatus.CONFLICT, "Paid orders can only be cancelled if the event was rescheduled");
      }
      if (event.getEventDate().isBefore(today)) {
        throw new ApiException(HttpStatus.CONFLICT, "Cannot cancel a paid order after the event date");
      }
      order.setRefundAmount(order.getFinalAmount());
      order.setStatus(OrderStatus.CANCELLED);
      return orderRepository.save(order);
    }

    long daysBeforeEvent = ChronoUnit.DAYS.between(today, event.getEventDate());
    if (daysBeforeEvent < MIN_DAYS_BEFORE_CANCEL) {
      throw new ApiException(HttpStatus.CONFLICT, "Orders can only be cancelled at least 3 days before the event");
    }
    order.setStatus(OrderStatus.CANCELLED);
    return orderRepository.save(order);
  }

  private int parseAddedTickets(JsonNode addedTicketsNode) {
    if (addedTicketsNode == null || addedTicketsNode.isNull() || !addedTicketsNode.isIntegralNumber()
        || !addedTicketsNode.canConvertToInt()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "addedTickets must be a whole number from 1 to 6");
    }
    int addedTickets = addedTicketsNode.asInt();
    if (addedTickets < 1 || addedTickets > MAX_ADDED_TICKETS) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "addedTickets must be a whole number from 1 to 6");
    }
    return addedTickets;
  }

  private int calculateAddFee(int unitPrice, int addedTickets) {
    int fullPriceCount = Math.min(addedTickets, FULL_PRICE_ADDED_TICKETS);
    int discountedCount = addedTickets - fullPriceCount;
    int discountedUnitPrice = (int) Math.round(unitPrice * (100 - ADDED_TICKET_DISCOUNT_PERCENT) / 100.0);
    return fullPriceCount * unitPrice + discountedCount * discountedUnitPrice;
  }

  @Transactional
  public Map<String, Object> addTickets(Long orderId, JsonNode addedTicketsNode) {
    int addedTickets = parseAddedTickets(addedTicketsNode);
    TicketOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can add tickets");
    }
    Event event = order.getEvent();
    LocalDate today = getToday();
    if (!event.getEventDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot add tickets on or after the event date");
    }
    if (order.getAddCount() >= MAX_ADD_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Tickets can be added at most 2 times per order");
    }
    int heldTickets = countHeldTickets(event.getId(), order.getTicketType());
    if (heldTickets + addedTickets > event.capacityFor(order.getTicketType())) {
      throw new ApiException(HttpStatus.CONFLICT, "Not enough " + order.getTicketType() + " seats left for this event");
    }

    int fee = calculateAddFee(event.priceFor(order.getTicketType()), addedTickets);
    int oldQuantity = order.getQuantity();
    int newQuantity = oldQuantity + addedTickets;

    order.setQuantity(newQuantity);
    order.setAddCount(order.getAddCount() + 1);
    order.setAddedFee(order.getAddedFee() + fee);
    TicketOrder saved = orderRepository.save(order);

    TicketAddition addition = new TicketAddition();
    addition.setOrderId(orderId);
    addition.setOldQuantity(oldQuantity);
    addition.setNewQuantity(newQuantity);
    addition.setAddedTickets(addedTickets);
    addition.setFee(fee);
    addition.setCreatedAt(today);
    additionRepository.save(addition);

    List<TicketAddition> history = additionRepository.findByOrderIdOrderByIdAsc(orderId);
    return Map.of("order", saved, "fee", fee, "history", history);
  }

  @Transactional
  public TicketOrder payOrder(Long orderId, String rawDiscountCode) {
    TicketOrder order = findOrder(orderId);
    if (order.getStatus() != OrderStatus.PENDING) {
      throw new ApiException(HttpStatus.CONFLICT, "Only PENDING orders can be paid");
    }
    Event event = order.getEvent();
    LocalDate today = getToday();
    if (event.getEventDate().isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Cannot pay for an event that is already over");
    }

    int subtotal = order.getTicketAmount() + order.getAddedFee();
    String appliedCode = null;
    int discount = 0;

    if (rawDiscountCode != null && !rawDiscountCode.isBlank()) {
      if (!DISCOUNT_CODE_TIX10.equals(rawDiscountCode)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid discount code");
      }
      if (order.getQuantity() < TIX10_MIN_QUANTITY) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Discount code TIX10 requires at least 2 tickets");
      }
      appliedCode = DISCOUNT_CODE_TIX10;
      discount = (int) Math.min(TIX10_MAX_DISCOUNT, (long) subtotal * TIX10_DISCOUNT_PERCENT / 100L);
    }

    int finalAmount = subtotal - discount;
    order.setDiscountCode(appliedCode);
    order.setDiscount(discount);
    order.setFinalAmount(finalAmount);
    order.setStatus(OrderStatus.PAID);
    order.setPaidDate(today);
    return orderRepository.save(order);
  }

  public SalesReportResponse getSalesReport(String rawFrom, String rawTo) {
    LocalDate from = parseStrictDate(rawFrom, "from");
    LocalDate to = parseStrictDate(rawTo, "to");
    if (from.isAfter(to)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "from date must not be after to date");
    }

    List<TicketOrder> paidList =
        orderRepository.findByStatusAndPaidDateBetweenOrderByIdAsc(OrderStatus.PAID, from, to);
    int paidOrders = paidList.size();
    int discountedOrders = (int) paidList.stream().filter(o -> o.getDiscount() > 0).count();
    int discountRatePercent = paidOrders == 0 ? 0 : (int) Math.round(discountedOrders * 100.0 / paidOrders);
    long totalRevenue = paidList.stream().mapToLong(TicketOrder::getFinalAmount).sum();

    return new SalesReportResponse(from, to, paidOrders, discountedOrders, discountRatePercent, totalRevenue);
  }
}
