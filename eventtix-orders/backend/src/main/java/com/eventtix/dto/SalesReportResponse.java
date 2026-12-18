package com.eventtix.dto;

import java.time.LocalDate;

public class SalesReportResponse {
  private LocalDate from;
  private LocalDate to;
  private int paidOrders;
  private int discountedOrders;
  private int discountRatePercent;
  private long totalRevenue;

  public SalesReportResponse() {}

  public SalesReportResponse(
      LocalDate from,
      LocalDate to,
      int paidOrders,
      int discountedOrders,
      int discountRatePercent,
      long totalRevenue) {
    this.from = from;
    this.to = to;
    this.paidOrders = paidOrders;
    this.discountedOrders = discountedOrders;
    this.discountRatePercent = discountRatePercent;
    this.totalRevenue = totalRevenue;
  }

  public LocalDate getFrom() { return from; }
  public void setFrom(LocalDate from) { this.from = from; }

  public LocalDate getTo() { return to; }
  public void setTo(LocalDate to) { this.to = to; }

  public int getPaidOrders() { return paidOrders; }
  public void setPaidOrders(int paidOrders) { this.paidOrders = paidOrders; }

  public int getDiscountedOrders() { return discountedOrders; }
  public void setDiscountedOrders(int discountedOrders) { this.discountedOrders = discountedOrders; }

  public int getDiscountRatePercent() { return discountRatePercent; }
  public void setDiscountRatePercent(int discountRatePercent) { this.discountRatePercent = discountRatePercent; }

  public long getTotalRevenue() { return totalRevenue; }
  public void setTotalRevenue(long totalRevenue) { this.totalRevenue = totalRevenue; }
}
