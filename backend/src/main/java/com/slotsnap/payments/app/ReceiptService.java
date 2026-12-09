package com.slotsnap.payments.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.slotsnap.booking.api.BookingPaymentPort;
import com.slotsnap.membership.api.MemberDirectory;
import com.slotsnap.membership.api.MemberSnapshot;
import com.slotsnap.payments.infra.PaymentEntity;
import com.slotsnap.payments.infra.RefundEntity;
import com.slotsnap.shared.domain.BookingId;
import com.slotsnap.shared.domain.Contracts;
import com.slotsnap.shared.domain.MemberId;
import com.slotsnap.shared.domain.Money;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * Generates a downloadable PDF tax invoice for a booking: invoice number, GST-style line items, the
 * frozen price breakdown, payments and refunds.
 */
@Service
public class ReceiptService {

  private static final DateTimeFormatter DATE =
      DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.of("Asia/Kolkata"));
  private static final BigDecimal GST_RATE = new BigDecimal("0.18");

  private final BookingPaymentPort bookingPort;
  private final PaymentService payments;
  private final MemberDirectory members;

  public ReceiptService(
      BookingPaymentPort bookingPort, PaymentService payments, MemberDirectory members) {
    this.bookingPort = bookingPort;
    this.payments = payments;
    this.members = members;
  }

  /** Renders the receipt for the owning member (or any admin). */
  public byte[] render(BookingId bookingId, MemberId requester, boolean admin) {
    BookingPaymentPort.PaymentTarget target = bookingPort.details(bookingId);
    if (!admin) {
      Contracts.require(
          target.memberId().equals(requester), "BOOKING_NOT_FOUND", "Booking not found");
    }
    MemberSnapshot member = members.require(target.memberId());
    List<PaymentEntity> paymentRows = payments.paymentsFor(bookingId, requester, true);
    List<RefundEntity> refundRows = payments.refundsFor(bookingId);
    JsonNode breakdown = target.priceBreakdown();

    try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      Document document = new Document(PageSize.A4, 48, 48, 54, 54);
      PdfWriter.getInstance(document, out);
      document.open();

      Font brand = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 20, new Color(16, 83, 67));
      Font heading = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
      Font body = FontFactory.getFont(FontFactory.HELVETICA, 10);
      Font small = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.DARK_GRAY);

      Paragraph title = new Paragraph("SlotSnap", brand);
      document.add(title);
      document.add(new Paragraph("Tax invoice / payment receipt", body));
      document.add(new Paragraph("GSTIN: 29ABCDE1234F1Z5 (sandbox)", small));
      document.add(new Paragraph(" "));

      PdfPTable meta = new PdfPTable(2);
      meta.setWidthPercentage(100);
      meta.addCell(cell("Invoice number", heading));
      meta.addCell(cell("INV-" + target.reference(), body));
      meta.addCell(cell("Booked by", heading));
      meta.addCell(cell(member.fullName() + " <" + member.email() + ">", body));
      meta.addCell(cell("Booking reference", heading));
      meta.addCell(cell(target.reference(), body));
      meta.addCell(cell("Session", heading));
      meta.addCell(cell(target.title() + " | " + DATE.format(target.slotStart()) + " IST", body));
      document.add(meta);
      document.add(new Paragraph(" "));

      PdfPTable items = new PdfPTable(new float[] {4f, 1f, 1.6f, 1.6f});
      items.setWidthPercentage(100);
      header(items, "Description");
      header(items, "Qty");
      header(items, "Rate");
      header(items, "Amount");
      Money base = money(breakdown, "baseAmount");
      Money afterMultiplier = money(breakdown, "afterMultiplier");
      Money discount = money(breakdown, "discountAmount");
      Money total = money(breakdown, "finalAmount");
      String strategy = breakdown.path("strategy").asText("Standard");
      BigDecimal multiplier = breakdown.path("multiplier").decimalValue();
      int discountPercent = breakdown.path("discountPercent").asInt();

      row(
          items,
          target.title() + " (" + target.kind() + ")",
          "1",
          format(base),
          format(base),
          body);
      String band = strategy + " pricing x" + multiplier.stripTrailingZeros().toPlainString();
      if (afterMultiplier.compareTo(base) >= 0) {
        Money adjustment = afterMultiplier.minus(base);
        if (!adjustment.isZero()) {
          row(items, band, "", "", format(adjustment), body);
        }
      } else {
        row(items, band + " (off-peak)", "", "", "-" + format(base.minus(afterMultiplier)), body);
      }
      if (discount.isPositive()) {
        row(
            items,
            "Membership discount " + discountPercent + "%",
            "",
            "",
            "-" + format(discount),
            body);
      }
      if (breakdown.path("creditApplied").asBoolean(false)) {
        Money creditValue = afterMultiplier.minus(discount);
        row(items, "Class credit applied", "", "", "-" + format(creditValue), body);
      }
      document.add(items);
      document.add(new Paragraph(" "));

      BigDecimal totalAmount = total.amount();
      BigDecimal taxable =
          totalAmount.divide(BigDecimal.ONE.add(GST_RATE), 2, RoundingMode.HALF_UP);
      BigDecimal gst = totalAmount.subtract(taxable);
      BigDecimal halfGst = gst.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);

      PdfPTable totals = new PdfPTable(new float[] {3f, 1.2f});
      totals.setWidthPercentage(55);
      totals.setHorizontalAlignment(Element.ALIGN_RIGHT);
      totalRow(totals, "Taxable value", format(Money.of(taxable)), body);
      totalRow(totals, "CGST 9%", format(Money.of(halfGst)), body);
      totalRow(totals, "SGST 9%", format(Money.of(gst.subtract(halfGst))), body);
      totalRow(totals, "Total paid (incl. GST)", format(total), heading);
      document.add(totals);
      document.add(new Paragraph(" "));

      document.add(new Paragraph("Payments", heading));
      if (paymentRows.isEmpty()) {
        document.add(new Paragraph("No payment was taken for this booking.", body));
      } else {
        for (PaymentEntity payment : paymentRows) {
          document.add(
              new Paragraph(
                  payment.getGateway()
                      + " "
                      + payment.getStatus()
                      + " "
                      + format(Money.of(payment.getAmount()))
                      + " (order "
                      + payment.getOrderId()
                      + ")",
                  body));
        }
      }
      if (!refundRows.isEmpty()) {
        document.add(new Paragraph(" "));
        document.add(new Paragraph("Refunds", heading));
        for (RefundEntity refund : refundRows) {
          document.add(
              new Paragraph(
                  format(Money.of(refund.getAmount()))
                      + " refunded on "
                      + DATE.format(refund.getCreatedAt())
                      + " - "
                      + refund.getReason(),
                  body));
        }
      }
      document.add(new Paragraph(" "));
      document.add(
          new Paragraph(
              "This is a computer-generated receipt issued in sandbox mode. "
                  + "Prices are snapshotted at booking time and never change afterwards.",
              small));
      document.close();
      return out.toByteArray();
    } catch (Exception e) {
      throw new IllegalStateException("Cannot render receipt for " + bookingId, e);
    }
  }

  private static PdfPCell cell(String text, Font font) {
    PdfPCell cell = new PdfPCell(new Phrase(text, font));
    cell.setBorder(0);
    cell.setPaddingBottom(4);
    return cell;
  }

  private static void header(PdfPTable table, String text) {
    PdfPCell cell =
        new PdfPCell(
            new Phrase(text, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, Color.WHITE)));
    cell.setBackgroundColor(new Color(16, 83, 67));
    cell.setPadding(6);
    table.addCell(cell);
  }

  private static void row(
      PdfPTable table, String description, String qty, String rate, String amount, Font font) {
    PdfPCell descriptionCell = new PdfPCell(new Phrase(description, font));
    descriptionCell.setPadding(6);
    table.addCell(descriptionCell);
    for (String value : new String[] {qty, rate, amount}) {
      PdfPCell cell = new PdfPCell(new Phrase(value, font));
      cell.setPadding(6);
      cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
      table.addCell(cell);
    }
  }

  private static void totalRow(PdfPTable table, String label, String value, Font font) {
    PdfPCell labelCell = new PdfPCell(new Phrase(label, font));
    labelCell.setBorder(0);
    labelCell.setPadding(3);
    labelCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
    table.addCell(labelCell);
    PdfPCell valueCell = new PdfPCell(new Phrase(value, font));
    valueCell.setBorder(0);
    valueCell.setPadding(3);
    valueCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
    table.addCell(valueCell);
  }

  private static Money money(JsonNode node, String field) {
    JsonNode value = node.path(field);
    if (value.isMissingNode() || value.isNull()) {
      return Money.ZERO;
    }
    return Money.of(value.path("amount").decimalValue());
  }

  private static String format(Money money) {
    return "INR " + money.amount().toPlainString();
  }
}
