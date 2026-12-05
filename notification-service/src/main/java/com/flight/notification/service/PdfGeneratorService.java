package com.flight.notification.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
public class PdfGeneratorService {

    private static final Logger logger = LoggerFactory.getLogger(PdfGeneratorService.class);
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    // Corporate Color Palette
    private static final Color PRIMARY_BLUE = new Color(30, 60, 114);      // #1e3c72
    private static final Color ACCENT_BLUE = new Color(42, 82, 152);       // #2a5298
    private static final Color DARK_GRAY = new Color(51, 65, 85);          // #334155
    private static final Color LIGHT_BG = new Color(248, 250, 252);        // #f8fafc
    private static final Color SUCCESS_GREEN = new Color(22, 163, 74);     // #16a34a
    private static final Color WARNING_ORANGE = new Color(217, 119, 6);    // #d97706
    private static final Color DANGER_RED = new Color(220, 38, 38);        // #dc2626
    private static final Color BORDER_COLOR = new Color(226, 232, 240);    // #e2e8f0

    private static final Font TITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, PRIMARY_BLUE);
    private static final Font SUBTITLE_FONT = FontFactory.getFont(FontFactory.HELVETICA, 10, Color.GRAY);
    private static final Font SECTION_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, PRIMARY_BLUE);
    private static final Font BOLD_FONT = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, DARK_GRAY);
    private static final Font REGULAR_FONT = FontFactory.getFont(FontFactory.HELVETICA, 10, DARK_GRAY);
    private static final Font SMALL_FONT = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.GRAY);

    // ==========================================
    // 1. E-TICKET & BOARDING PASS PDF
    // ==========================================
    public byte[] generateETicketPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "OFFICIAL ELECTRONIC TICKET & BOARDING PASS", "ISSUED & CONFIRMED");

            String pnr = str(data.get("bookingReference"), "BK-SW999");
            String passenger = str(data.get("passengerName"), "Valued Passenger");
            String flightNo = str(data.get("flightNumber"), "N/A");
            String origin = str(data.get("source"), "N/A");
            String dest = str(data.get("destination"), "N/A");
            String seat = str(data.get("seatNumber"), "N/A");
            String fare = str(data.get("fareAmount"), "0.00");
            String depTime = str(data.get("departureTime"), "N/A");

            // PNR Highlight Card
            PdfPTable pnrTable = new PdfPTable(2);
            pnrTable.setWidthPercentage(100);
            pnrTable.setSpacingBefore(10f);
            pnrTable.setSpacingAfter(15f);

            PdfPCell c1 = createCell("BOOKING REFERENCE (PNR)\n" + pnr, SECTION_FONT, LIGHT_BG);
            c1.setPadding(12f);
            PdfPCell c2 = createCell("STATUS: CONFIRMED / TICKET ISSUED\nClass: Standard / Selected", BOLD_FONT, LIGHT_BG);
            c2.setPadding(12f);
            c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
            pnrTable.addCell(c1);
            pnrTable.addCell(c2);
            document.add(pnrTable);

            // Flight Schedule Table
            document.add(new Paragraph("Flight Itinerary", SECTION_FONT));
            PdfPTable flightTable = new PdfPTable(4);
            flightTable.setWidthPercentage(100);
            flightTable.setSpacingBefore(5f);
            flightTable.setSpacingAfter(15f);

            addTableHeader(flightTable, "Flight", "Departure", "Destination", "Departure Time");
            addTableRow(flightTable, flightNo, origin, dest, depTime);
            document.add(flightTable);

            // Passenger Table
            document.add(new Paragraph("Passenger & Meal Allocation", SECTION_FONT));
            PdfPTable passTable = new PdfPTable(5);
            passTable.setWidthPercentage(100);
            passTable.setSpacingBefore(5f);
            passTable.setSpacingAfter(15f);

            addTableHeader(passTable, "Passenger Name", "Seat", "Cabin Class", "Meal Selection", "Status");

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> passengersList = (List<Map<String, Object>>) data.get("passengers");
            if (passengersList != null && !passengersList.isEmpty()) {
                for (Map<String, Object> p : passengersList) {
                    String pMeal = str(p.get("mealName"), "Standard Catering");
                    addTableRow(passTable,
                            str(p.get("fullName"), "Passenger"),
                            str(p.get("seatNumber"), "Assigned"),
                            str(p.get("travelClass"), "Economy"),
                            pMeal,
                            "Confirmed");
                }
            } else {
                String primaryMeal = str(data.get("mealName"), "Standard Catering");
                addTableRow(passTable, passenger, seat, "Confirmed", primaryMeal, "Boarding Ready");
            }
            document.add(passTable);

            // Fare Summary & Simulated Barcode
            PdfPTable fareTable = new PdfPTable(2);
            fareTable.setWidthPercentage(100);
            fareTable.setSpacingBefore(5f);
            fareTable.setSpacingAfter(20f);

            PdfPCell barcodeCell = createCell("|||||||| ||||| |||||| |||||||| ||||| ||||||\n" + pnr + " • SKYWINGS SECURE PASS", BOLD_FONT, LIGHT_BG);
            barcodeCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            barcodeCell.setPadding(15f);

            PdfPCell fareCell = createCell("Total Fare Paid: INR " + fare + "\nPayment Status: PAID & SETTLED\nInstant Confirmation Guarantee", BOLD_FONT, LIGHT_BG);
            fareCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            fareCell.setPadding(15f);

            fareTable.addCell(barcodeCell);
            fareTable.addCell(fareCell);
            document.add(fareTable);

            addTerms(document, "• Please carry a valid government photo ID matching passenger names.\n" +
                    "• Airport check-in closes 60 minutes prior to departure; boarding gates close 25 minutes prior.\n" +
                    "• Check-in baggage allowance: 15kg per passenger; Hand baggage: 7kg.");
        });
    }

    // ==========================================
    // 2. BOOKING CANCELLATION SUMMARY PDF
    // ==========================================
    public byte[] generateCancellationPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "BOOKING CANCELLATION & REFUND SUMMARY", "CANCELLED");

            String pnr = str(data.get("bookingReference"), "BK-SW999");
            String passenger = str(data.get("passengerName"), "Valued Customer");
            String flightNo = str(data.get("flightNumber"), "Flight");
            String originalFare = str(data.get("fareAmount"), "5,000.00");
            String refundPct = str(data.get("refundPercentage"), "75");
            String refundAmt = str(data.get("refundAmount"), "3,750.00");

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setSpacingBefore(15f);
            table.setSpacingAfter(15f);

            addTableRow(table, "Booking Reference (PNR):", pnr);
            addTableRow(table, "Passenger Name:", passenger);
            addTableRow(table, "Flight Number:", flightNo);
            addTableRow(table, "Cancellation Date:", LocalDateTime.now().format(DATE_FORMATTER));
            addTableRow(table, "Original Fare Paid:", "INR " + originalFare);
            addTableRow(table, "Refund Policy Applied:", refundPct + "% Refund Tier");
            addTableRow(table, "Net Refund Credited:", "INR " + refundAmt);
            document.add(table);

            addTerms(document, "• The refund of INR " + refundAmt + " has been initiated to your original payment method.\n" +
                    "• Bank reflection time: 3 to 5 business days depending on your issuing bank.\n" +
                    "• For any queries regarding this cancellation, quote PNR: " + pnr + ".");
        });
    }

    // ==========================================
    // 3. REFUND REQUEST ACKNOWLEDGMENT PDF
    // ==========================================
    public byte[] generateRefundRequestPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "REFUND REQUEST ACKNOWLEDGMENT", "UNDER REVIEW");

            String pnr = str(data.get("bookingReference"), "BK-SW999");
            String passenger = str(data.get("passengerName"), "Valued Customer");
            String reason = str(data.get("reason"), "Customer Request");
            String requestedAmt = str(data.get("fareAmount"), "5,000.00");

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setSpacingBefore(15f);
            table.setSpacingAfter(15f);

            addTableRow(table, "Booking Reference (PNR):", pnr);
            addTableRow(table, "Customer Name:", passenger);
            addTableRow(table, "Request Timestamp:", LocalDateTime.now().format(DATE_FORMATTER));
            addTableRow(table, "Reason for Refund:", reason);
            addTableRow(table, "Requested Amount:", "INR " + requestedAmt);
            addTableRow(table, "Current Status:", "Pending Admin / Support Review");
            document.add(table);

            addTerms(document, "• Your refund request has been logged in SkyWings central claims registry.\n" +
                    "• Airline operations audit will process this within 24 to 48 hours.\n" +
                    "• You will receive immediate email notification upon decision.");
        });
    }

    // ==========================================
    // 4. REFUND APPROVED / CREDIT NOTE PDF
    // ==========================================
    public byte[] generateRefundApprovedPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "OFFICIAL REFUND CREDIT NOTE & APPROVAL", "REFUND APPROVED");

            String pnr = str(data.get("bookingReference"), "BK-SW999");
            String passenger = str(data.get("passengerName"), "Valued Customer");
            String refundRef = str(data.get("paymentReference"), "RF-" + System.currentTimeMillis());
            String approvedAmt = str(data.get("refundAmount"), "5,000.00");

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setSpacingBefore(15f);
            table.setSpacingAfter(15f);

            addTableRow(table, "Booking Reference (PNR):", pnr);
            addTableRow(table, "Passenger Name:", passenger);
            addTableRow(table, "Refund Transaction Ref:", refundRef);
            addTableRow(table, "Approved Refund Amount:", "INR " + approvedAmt);
            addTableRow(table, "Approval Date:", LocalDateTime.now().format(DATE_FORMATTER));
            addTableRow(table, "Refund Method:", "Original Payment Source (Auto-Credit)");
            document.add(table);

            addTerms(document, "• SkyWings Finance has authorized the credit of INR " + approvedAmt + ".\n" +
                    "• The refund reference " + refundRef + " has been transmitted to the acquiring bank.\n" +
                    "• Funds usually credit within 3-5 working days.");
        });
    }

    // ==========================================
    // 5. REFUND DENIED / REJECTED PDF
    // ==========================================
    public byte[] generateRefundDeniedPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "REFUND AUDIT DECISION NOTICE", "REFUND DENIED");

            String pnr = str(data.get("bookingReference"), "BK-SW999");
            String passenger = str(data.get("passengerName"), "Valued Customer");
            String reason = str(data.get("reason"), "Ticket cancelled after non-refundable cutoff time / No-Show policy.");

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setSpacingBefore(15f);
            table.setSpacingAfter(15f);

            addTableRow(table, "Booking Reference (PNR):", pnr);
            addTableRow(table, "Customer Name:", passenger);
            addTableRow(table, "Decision Timestamp:", LocalDateTime.now().format(DATE_FORMATTER));
            addTableRow(table, "Decision Result:", "Refund Denied / Rejected");
            addTableRow(table, "Decision Reason:", reason);
            document.add(table);

            addTerms(document, "• According to SkyWings Fare Tariff and DGCA cancellation guidelines, this reservation was ineligible for refund.\n" +
                    "• If you believe this decision was made in error, please contact grievance@skywings.com with supporting documentation.");
        });
    }

    // ==========================================
    // 6. RESCHEDULED FLIGHT ITINERARY PDF
    // ==========================================
    public byte[] generateRescheduledPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "RESCHEDULED FLIGHT ITINERARY ADVISORY", "SCHEDULE UPDATED");

            String flightNo = str(data.get("flightNumber"), "N/A");
            String passenger = str(data.get("passengerName"), "Valued Passenger");
            String origin = str(data.get("origin"), "N/A");
            String dest = str(data.get("destination"), "N/A");
            String oldDep = str(data.get("oldDepartureTime"), "N/A");
            String newDep = str(data.get("newDepartureTime"), "N/A");

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setSpacingBefore(15f);
            table.setSpacingAfter(15f);

            addTableRow(table, "Passenger Name:", passenger);
            addTableRow(table, "Flight Number:", flightNo);
            addTableRow(table, "Route:", origin + " -> " + dest);
            addTableRow(table, "Original Scheduled Departure:", oldDep);
            addTableRow(table, "REVISED Scheduled Departure:", newDep);
            addTableRow(table, "Advice:", "Arrive at airport 2 hours before revised departure.");
            document.add(table);

            addTerms(document, "• Your seat assignments remain reserved on the revised flight schedule.\n" +
                    "• If this revised time does not suit your schedule, you may rebook or request a free change via SkyWings portal.");
        });
    }

    // ==========================================
    // 7. WELCOME KIT & MEMBERSHIP PASS PDF
    // ==========================================
    public byte[] generateWelcomeKitPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "SKYWINGS FREQUENT FLYER WELCOME KIT", "ACTIVE MEMBER");

            String fullName = str(data.get("fullName"), "Valued Member");
            String email = str(data.get("email"), "customer@example.com");
            String memberId = "SW-" + Math.abs(email.hashCode() % 1000000);

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setSpacingBefore(15f);
            table.setSpacingAfter(15f);

            addTableRow(table, "Member Name:", fullName);
            addTableRow(table, "Membership ID:", memberId);
            addTableRow(table, "Registered Email:", email);
            addTableRow(table, "Membership Tier:", "SkyWings Explorer (Silver)");
            addTableRow(table, "Membership Activation:", LocalDateTime.now().format(DATE_FORMATTER));
            document.add(table);

            addTerms(document, "Welcome privileges include:\n" +
                    "• Instant live radar tracking with real-time route updates.\n" +
                    "• Preferred cabin seat pre-selection across Boeing and Airbus fleets.\n" +
                    "• Multi-city and round-trip automated split-itinerary bookings.");
        });
    }

    // ==========================================
    // 8. OFFICIAL TAX INVOICE PDF
    // ==========================================
    public byte[] generateTaxInvoicePdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "TAX INVOICE - SKYWINGS AIRLINES LTD.", "OFFICIAL TAX INVOICE");

            String pnr = str(data.get("bookingReference"), "BK-SW999");
            String passenger = str(data.get("passengerName"), "Valued Customer");
            String flightNo = str(data.get("flightNumber"), "Flight");
            String totalAmtStr = str(data.get("fareAmount"), "0.00");
            double total = 0.0;
            try {
                total = Double.parseDouble(totalAmtStr.replace(",", ""));
            } catch (Exception ignored) {}

            double baseFare = Math.round(total * 0.84 * 100.0) / 100.0;
            double gst = Math.round(total * 0.16 * 100.0) / 100.0;

            String invNo = "INV-" + pnr;

            PdfPTable metaTable = new PdfPTable(2);
            metaTable.setWidthPercentage(100);
            metaTable.setSpacingBefore(10f);
            metaTable.setSpacingAfter(15f);

            addTableRow(metaTable, "Invoice Number: " + invNo, "Date: " + LocalDateTime.now().format(DATE_FORMATTER));
            addTableRow(metaTable, "GSTIN: 07AAACS1429B1Z1", "Booking PNR: " + pnr);
            addTableRow(metaTable, "Billed To: " + passenger, "Flight: " + flightNo);
            document.add(metaTable);

            // Itemized Table
            PdfPTable fareTable = new PdfPTable(3);
            fareTable.setWidthPercentage(100);
            fareTable.setSpacingBefore(5f);
            fareTable.setSpacingAfter(15f);

            addTableHeader(fareTable, "Description", "SAC Code", "Amount (INR)");
            addTableRow(fareTable, "Air Passenger Transport (Base Fare)", "996411", String.format("%.2f", baseFare));
            addTableRow(fareTable, "CGST (9%) + SGST (9%) Airline Tax", "996411", String.format("%.2f", gst));
            addTableRow(fareTable, "Total Invoice Amount Paid", "-", "INR " + String.format("%.2f", total));
            document.add(fareTable);

            addTerms(document, "• This is an electronically generated Tax Invoice under Section 31 of CGST Act, 2017.\n" +
                    "• Input Tax Credit (ITC) is applicable subject to valid GSTIN declaration.");
        });
    }

    // ==========================================
    // 9. FLIGHT DELAY ADVISORY PDF
    // ==========================================
    public byte[] generateFlightDelayPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "FLIGHT DELAY ADVISORY NOTICE", "DELAYED");

            String flightNo = str(data.get("flightNumber"), "N/A");
            String passenger = str(data.get("passengerName"), "Valued Passenger");
            String origin = str(data.get("origin"), "N/A");
            String dest = str(data.get("destination"), "N/A");
            String delayMin = str(data.get("delayMinutes"), "N/A");
            String reason = str(data.get("delayReason"), "Operational reasons");
            String newDep = str(data.get("newDepartureTime"), "N/A");

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            table.setSpacingBefore(15f);
            table.setSpacingAfter(15f);

            addTableRow(table, "Passenger Name:", passenger);
            addTableRow(table, "Flight Number:", flightNo);
            addTableRow(table, "Sector:", origin + " -> " + dest);
            addTableRow(table, "Delay Duration:", delayMin + " Minutes");
            addTableRow(table, "Estimated Departure:", newDep);
            addTableRow(table, "Primary Reason:", reason);
            document.add(table);

            addTerms(document, "• Complimentary refreshments are available at SkyWings boarding gate counters.\n" +
                    "• Our ground support staff is available at the terminal service desk for further assistance.");
        });
    }

    // ==========================================
    // 10. EXECUTIVE OPERATIONS & METRICS REPORT PDF
    // ==========================================
    public byte[] generateOperationsReportPdf(Map<String, Object> data) {
        return createDocument((document, writer) -> {
            addHeader(document, "EXECUTIVE OPERATIONS & ANALYTICS REPORT", "OFFICIAL REPORT");

            String reportDate = LocalDateTime.now().format(DATE_FORMATTER);
            String adminUser = str(data.get("adminUser"), "Operations Administrator");
            String totalFlights = str(data.get("totalFlights"), "0");
            String activeFlights = str(data.get("activeFlights"), "0");
            String scheduledFlights = str(data.get("scheduledFlights"), "0");
            String cancelledFlights = str(data.get("cancelledFlights"), "0");
            String totalCustomers = str(data.get("totalCustomers"), "0");
            String totalBookings = str(data.get("totalBookings"), "0");
            String totalRevenue = str(data.get("totalRevenue"), "0.00");
            String pendingPayments = str(data.get("pendingPayments"), "0");

            // Meta Info
            PdfPTable metaTable = new PdfPTable(2);
            metaTable.setWidthPercentage(100);
            metaTable.setSpacingBefore(10f);
            metaTable.setSpacingAfter(15f);

            PdfPCell c1 = createCell("REPORT METRIC SCOPE\nFlight Operations & Commercial Analytics", SECTION_FONT, LIGHT_BG);
            c1.setPadding(10f);
            PdfPCell c2 = createCell("GENERATED ON: " + reportDate + "\nAUTHORITY: " + adminUser, BOLD_FONT, LIGHT_BG);
            c2.setPadding(10f);
            c2.setHorizontalAlignment(Element.ALIGN_RIGHT);
            metaTable.addCell(c1);
            metaTable.addCell(c2);
            document.add(metaTable);

            // 8 Metrics Table
            PdfPTable kpiTable = new PdfPTable(3);
            kpiTable.setWidthPercentage(100);
            kpiTable.setWidths(new float[]{1.5f, 3.5f, 2.5f});
            kpiTable.setSpacingAfter(15f);

            addTableHeader(kpiTable, "Metric Code", "Key Performance Indicator (KPI)", "Current Value");
            addTableRow(kpiTable, "FL-01", "✈ Total Flights", totalFlights + " Routes");
            addTableRow(kpiTable, "FL-02", "🟢 Active Flights", activeFlights + " In-Flight / Ops");
            addTableRow(kpiTable, "FL-03", "🟡 Scheduled Flights", scheduledFlights + " Upcoming");
            addTableRow(kpiTable, "FL-04", "🔴 Cancelled Flights", cancelledFlights + " Grounded");
            addTableRow(kpiTable, "US-01", "👥 Total Customers", totalCustomers + " Passengers");
            addTableRow(kpiTable, "BK-01", "🎫 Total Bookings", totalBookings + " Reservations");
            addTableRow(kpiTable, "RV-01", "💰 Total Revenue", "INR " + totalRevenue);
            addTableRow(kpiTable, "PY-01", "💳 Pending Payments", pendingPayments + " Pending Checkout");
            document.add(kpiTable);

            addTerms(document, "• This operational report is strictly generated for SkyWings Aviation Executive Operations.\n" +
                    "• All metric tallies are validated in real-time against central flight and booking database clusters.\n" +
                    "• SkyWings Operations Command Center • Flight Monitoring & Safety Bureau.");
        });
    }

    // ==========================================
    // HELPER UTILITIES
    // ==========================================
    private interface DocumentContentWriter {
        void write(Document doc, PdfWriter writer) throws Exception;
    }

    private byte[] createDocument(DocumentContentWriter writerFunc) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            Document document = new Document(PageSize.A4, 36, 36, 36, 36);
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            document.open();

            writerFunc.write(document, writer);

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            logger.error("Failed to generate PDF: {}", e.getMessage(), e);
            return new byte[0];
        }
    }

    private void addHeader(Document doc, String title, String badgeText) throws DocumentException {
        PdfPTable headerTable = new PdfPTable(2);
        headerTable.setWidthPercentage(100);
        headerTable.setSpacingAfter(12f);

        PdfPCell logoCell = new PdfPCell();
        logoCell.setBorder(Rectangle.NO_BORDER);
        Paragraph logoPara = new Paragraph("✈ SKYWINGS AIRLINES", TITLE_FONT);
        Paragraph subPara = new Paragraph("World-Class Aviation Network • Global Operations", SUBTITLE_FONT);
        logoCell.addElement(logoPara);
        logoCell.addElement(subPara);

        PdfPCell badgeCell = new PdfPCell();
        badgeCell.setBorder(Rectangle.NO_BORDER);
        badgeCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        Paragraph docTitle = new Paragraph(title, SECTION_FONT);
        docTitle.setAlignment(Element.ALIGN_RIGHT);
        Paragraph badge = new Paragraph("[" + badgeText + "]", BOLD_FONT);
        badge.setAlignment(Element.ALIGN_RIGHT);
        badgeCell.addElement(docTitle);
        badgeCell.addElement(badge);

        headerTable.addCell(logoCell);
        headerTable.addCell(badgeCell);
        doc.add(headerTable);

        // Divider Line
        PdfPTable divider = new PdfPTable(1);
        divider.setWidthPercentage(100);
        divider.setSpacingAfter(10f);
        PdfPCell line = new PdfPCell();
        line.setFixedHeight(2f);
        line.setBackgroundColor(PRIMARY_BLUE);
        line.setBorder(Rectangle.NO_BORDER);
        divider.addCell(line);
        doc.add(divider);
    }

    private void addTableHeader(PdfPTable table, String... headers) {
        for (String h : headers) {
            PdfPCell c = new PdfPCell(new Phrase(h, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE)));
            c.setBackgroundColor(PRIMARY_BLUE);
            c.setPadding(6f);
            c.setBorderColor(BORDER_COLOR);
            table.addCell(c);
        }
    }

    private void addTableRow(PdfPTable table, String... values) {
        for (String v : values) {
            PdfPCell c = new PdfPCell(new Phrase(v, REGULAR_FONT));
            c.setBackgroundColor(Color.WHITE);
            c.setPadding(6f);
            c.setBorderColor(BORDER_COLOR);
            table.addCell(c);
        }
    }

    private PdfPCell createCell(String text, Font font, Color bg) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(bg);
        cell.setBorderColor(BORDER_COLOR);
        cell.setPadding(8f);
        return cell;
    }

    private void addTerms(Document doc, String terms) throws DocumentException {
        Paragraph title = new Paragraph("Important Travel Guidelines & Terms", SECTION_FONT);
        title.setSpacingBefore(10f);
        title.setSpacingAfter(4f);
        doc.add(title);

        Paragraph text = new Paragraph(terms, SMALL_FONT);
        text.setLeading(12f);
        doc.add(text);

        Paragraph footer = new Paragraph("\nSkyWings Customer Care: 1800-SKYWINGS • support@flightbooking.com • www.skywings.aero", SMALL_FONT);
        footer.setAlignment(Element.ALIGN_CENTER);
        doc.add(footer);
    }

    private String str(Object obj, String defaultVal) {
        if (obj == null) return defaultVal;
        String s = obj.toString().trim();
        return s.isEmpty() ? defaultVal : s;
    }
}
