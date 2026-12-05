package com.flight.invoice.service;

import com.flight.invoice.dto.InvoiceRequest;
import com.flight.invoice.dto.InvoiceResponse;
import com.flight.invoice.entity.Invoice;
import com.flight.invoice.exception.ResourceNotFoundException;
import com.flight.invoice.messaging.InvoiceEventPublisher;
import com.flight.invoice.repository.InvoiceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InvoiceServiceImplTest {

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private InvoiceEventPublisher invoiceEventPublisher;

    @InjectMocks
    private InvoiceServiceImpl invoiceService;

    private Invoice sampleInvoice;

    @BeforeEach
    void setUp() {
        sampleInvoice = new Invoice();
        sampleInvoice.setId(1L);
        sampleInvoice.setInvoiceNumber("INV-12345678");
        sampleInvoice.setBookingId(1001L);
        sampleInvoice.setPaymentId(2001L);
        sampleInvoice.setUserId(50L);
        sampleInvoice.setPassengerName("John Doe");
        sampleInvoice.setAmount(new BigDecimal("5000.00"));
        sampleInvoice.setTax(new BigDecimal("500.00"));
        sampleInvoice.setTotalAmount(new BigDecimal("5500.00"));
        sampleInvoice.setInvoiceStatus("GENERATED");
        sampleInvoice.setGeneratedAt(LocalDateTime.now());
    }

    @Test
    @DisplayName("createInvoice - Successfully creates invoice and publishes event")
    void testCreateInvoice_Success() {
        InvoiceRequest request = new InvoiceRequest(
                1001L, 2001L, 50L, "John Doe",
                new BigDecimal("5000.00"), new BigDecimal("500.00"), new BigDecimal("5500.00")
        );

        when(invoiceRepository.save(any(Invoice.class))).thenReturn(sampleInvoice);

        InvoiceResponse response = invoiceService.createInvoice(request);

        assertNotNull(response);
        assertEquals("INV-12345678", response.getInvoiceNumber());
        assertEquals(new BigDecimal("5500.00"), response.getTotalAmount());
        verify(invoiceRepository, times(1)).save(any(Invoice.class));
        verify(invoiceEventPublisher, times(1)).publishInvoiceGenerated(any());
    }

    @Test
    @DisplayName("getAllInvoices - Returns list of all invoices")
    void testGetAllInvoices() {
        when(invoiceRepository.findAll()).thenReturn(Arrays.asList(sampleInvoice));

        List<InvoiceResponse> list = invoiceService.getAllInvoices();

        assertNotNull(list);
        assertEquals(1, list.size());
        assertEquals("INV-12345678", list.get(0).getInvoiceNumber());
    }

    @Test
    @DisplayName("getInvoiceById - Success returns InvoiceResponse")
    void testGetInvoiceById_Success() {
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(sampleInvoice));

        InvoiceResponse response = invoiceService.getInvoiceById(1L);

        assertNotNull(response);
        assertEquals(1L, response.getId());
    }

    @Test
    @DisplayName("getInvoiceById - Not found throws ResourceNotFoundException")
    void testGetInvoiceById_NotFound() {
        when(invoiceRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> invoiceService.getInvoiceById(99L));
    }

    @Test
    @DisplayName("getInvoiceByInvoiceNumber - Success returns invoice")
    void testGetInvoiceByInvoiceNumber_Success() {
        when(invoiceRepository.findByInvoiceNumber("INV-12345678")).thenReturn(Optional.of(sampleInvoice));

        InvoiceResponse response = invoiceService.getInvoiceByInvoiceNumber("INV-12345678");

        assertNotNull(response);
        assertEquals("INV-12345678", response.getInvoiceNumber());
    }

    @Test
    @DisplayName("getInvoiceByBookingId - Returns invoice for booking")
    void testGetInvoiceByBookingId_Success() {
        when(invoiceRepository.findByBookingId(1001L)).thenReturn(Optional.of(sampleInvoice));

        InvoiceResponse response = invoiceService.getInvoiceByBookingId(1001L);

        assertNotNull(response);
        assertEquals(1001L, response.getBookingId());
    }

    @Test
    @DisplayName("getInvoicesByUserId - Returns list of invoices for user")
    void testGetInvoicesByUserId() {
        when(invoiceRepository.findByUserId(50L)).thenReturn(Arrays.asList(sampleInvoice));

        List<InvoiceResponse> list = invoiceService.getInvoicesByUserId(50L);

        assertNotNull(list);
        assertEquals(1, list.size());
    }

    @Test
    @DisplayName("cancelInvoice - Cancels invoice record")
    void testCancelInvoice_Success() {
        when(invoiceRepository.findById(1L)).thenReturn(Optional.of(sampleInvoice));
        when(invoiceRepository.save(any(Invoice.class))).thenReturn(sampleInvoice);

        InvoiceResponse response = invoiceService.cancelInvoice(1L);

        assertNotNull(response);
        assertEquals("CANCELLED", sampleInvoice.getInvoiceStatus());
        verify(invoiceRepository, times(1)).save(sampleInvoice);
    }

    @Test
    @DisplayName("handleBookingCancelled - Marks invoice as CANCELLED")
    void testHandleBookingCancelled() {
        when(invoiceRepository.findByBookingId(1001L)).thenReturn(Optional.of(sampleInvoice));
        when(invoiceRepository.save(any(Invoice.class))).thenReturn(sampleInvoice);

        invoiceService.handleBookingCancelled(1001L);

        assertEquals("CANCELLED", sampleInvoice.getInvoiceStatus());
        verify(invoiceRepository, times(1)).save(sampleInvoice);
    }
}
