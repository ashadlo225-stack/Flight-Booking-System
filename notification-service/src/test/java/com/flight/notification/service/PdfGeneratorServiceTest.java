package com.flight.notification.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PdfGeneratorServiceTest {

    private PdfGeneratorService pdfGeneratorService;

    @BeforeEach
    void setUp() {
        pdfGeneratorService = new PdfGeneratorService();
    }

    @Test
    @DisplayName("generateETicketPdf - Successfully produces non-empty PDF byte array")
    void testGenerateETicketPdf() {
        Map<String, Object> data = new HashMap<>();
        data.put("bookingReference", "BK-TEST1234");
        data.put("passengerName", "John Doe");
        data.put("flightNumber", "SW-101");
        data.put("source", "DEL");
        data.put("destination", "BOM");
        data.put("seatNumber", "12A");
        data.put("fareAmount", "5000.00");

        byte[] pdfBytes = pdfGeneratorService.generateETicketPdf(data);

        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
    }

    @Test
    @DisplayName("generateTaxInvoicePdf - Successfully produces non-empty PDF byte array")
    void testGenerateTaxInvoicePdf() {
        Map<String, Object> data = new HashMap<>();
        data.put("invoiceNumber", "INV-TEST1234");
        data.put("passengerName", "John Doe");
        data.put("amount", "5000.00");
        data.put("totalAmount", "5500.00");

        byte[] pdfBytes = pdfGeneratorService.generateTaxInvoicePdf(data);

        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
    }

    @Test
    @DisplayName("generateCancellationPdf - Successfully produces PDF byte array")
    void testGenerateCancellationPdf() {
        Map<String, Object> data = new HashMap<>();
        data.put("bookingReference", "BK-TEST1234");
        data.put("passengerName", "John Doe");
        data.put("refundAmount", "3750.00");
        data.put("refundPercentage", "75");

        byte[] pdfBytes = pdfGeneratorService.generateCancellationPdf(data);

        assertNotNull(pdfBytes);
        assertTrue(pdfBytes.length > 0);
    }
}
