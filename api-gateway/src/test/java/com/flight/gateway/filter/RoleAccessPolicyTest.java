package com.flight.gateway.filter;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoleAccessPolicyTest {

    private static boolean allowed(String role, String method, String path) {
        return RoleAccessPolicy.isAllowed(role, method, path);
    }

    // ---- what a customer must be blocked from ------------------------------------------------

    @Test
    @DisplayName("Customers cannot change flights, fares, aircraft, schedules or tracking")
    void customerCannotWriteOperationsData() {
        assertFalse(allowed("CUSTOMER", "DELETE", "/api/flights/1"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/flights"));
        assertFalse(allowed("CUSTOMER", "PUT", "/api/fares/3"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/flights/aircraft"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/flights/schedules/4/generate"));
        assertFalse(allowed("CUSTOMER", "PATCH", "/api/flight-tracking/9/delay"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/flight-tracking/sync-now"));
    }

    @Test
    @DisplayName("Customers cannot list all bookings or use review and refund actions")
    void customerCannotUseStaffBookingActions() {
        assertFalse(allowed("CUSTOMER", "GET", "/api/bookings"));
        assertFalse(allowed("CUSTOMER", "GET", "/api/bookings/flight/7"));
        assertFalse(allowed("CUSTOMER", "DELETE", "/api/bookings/12"));
        assertFalse(allowed("CUSTOMER", "PUT", "/api/bookings/12"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/bookings/BK-ABC/support-review"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/bookings/BK-ABC/admin-review"));
        assertFalse(allowed("CUSTOMER", "GET", "/api/bookings/cancellations/pending-support"));
        assertFalse(allowed("CUSTOMER", "GET", "/api/bookings/refunds/pending-admin"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/payments/5/refund"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/invoices/5/cancel"));
    }

    @Test
    @DisplayName("Customers cannot confirm a booking themselves; staff still can")
    void confirmIsNotForCustomers() {
        assertFalse(allowed("CUSTOMER", "POST", "/api/bookings/BK-ABC/confirm"));
        assertFalse(allowed("CUSTOMER", "PUT", "/api/bookings/12/confirm"));
        assertFalse(allowed("CUSTOMER", "PATCH", "/api/bookings/confirm/BK-ABC"));
        assertTrue(allowed("SUPPORT", "POST", "/api/bookings/BK-ABC/confirm"));
        assertTrue(allowed("ADMIN", "POST", "/api/bookings/BK-ABC/confirm"));
    }

    @Test
    @DisplayName("Customers cannot reconfigure seats, but can still hold, book and release them")
    void seatRules() {
        assertFalse(allowed("CUSTOMER", "POST", "/api/seats/configure-cabin"));
        assertFalse(allowed("CUSTOMER", "POST", "/api/seats/backfill"));
        assertFalse(allowed("CUSTOMER", "DELETE", "/api/seats/44"));
        assertTrue(allowed("CUSTOMER", "POST", "/api/seats/44/hold"));
        assertTrue(allowed("CUSTOMER", "PUT", "/api/seats/44/book"));
        assertTrue(allowed("CUSTOMER", "POST", "/api/seats/44/release"));
        assertTrue(allowed("CUSTOMER", "PATCH", "/api/seats/flight/3/seat/12A/checkin"));
    }

    // ---- what a customer must still be able to do (existing flows) ---------------------------

    @Test
    @DisplayName("Customer booking, payment, check-in and profile flows stay open")
    void customerFlowsStayOpen() {
        assertTrue(allowed("CUSTOMER", "POST", "/api/bookings"));
        assertTrue(allowed("CUSTOMER", "GET", "/api/bookings/12"));
        assertTrue(allowed("CUSTOMER", "GET", "/api/bookings/reference/BK-ABC"));
        assertTrue(allowed("CUSTOMER", "GET", "/api/bookings/user/5"));
        assertTrue(allowed("CUSTOMER", "POST", "/api/bookings/BK-ABC/request-cancellation"));
        assertTrue(allowed("CUSTOMER", "POST", "/api/bookings/BK-ABC/cancel"));
        assertTrue(allowed("CUSTOMER", "POST", "/api/bookings/BK-ABC/reschedule"));
        assertTrue(allowed("CUSTOMER", "POST", "/api/payments"));
        assertTrue(allowed("CUSTOMER", "GET", "/api/payments/booking/12"));
        assertTrue(allowed("CUSTOMER", "POST", "/api/checkins"));
        assertTrue(allowed("CUSTOMER", "PUT", "/api/profiles/user/5"));
        assertTrue(allowed("CUSTOMER", "POST", "/api/notifications/support/ticket"));
        assertTrue(allowed("CUSTOMER", "GET", "/api/flights/search"));
    }

    // ---- staff roles -------------------------------------------------------------------------

    @Test
    @DisplayName("Admin can do everything covered by the rules")
    void adminAllowed() {
        assertTrue(allowed("ADMIN", "DELETE", "/api/flights/1"));
        assertTrue(allowed("ADMIN", "GET", "/api/bookings"));
        assertTrue(allowed("ADMIN", "POST", "/api/bookings/BK-ABC/admin-review"));
        assertTrue(allowed("ADMIN", "POST", "/api/payments/5/refund"));
        assertTrue(allowed("ADMIN", "POST", "/api/seats/configure-cabin"));
    }

    @Test
    @DisplayName("Support reviews cancellations and refunds payments but cannot approve refunds or edit flights")
    void supportRules() {
        assertTrue(allowed("SUPPORT", "GET", "/api/bookings"));
        assertTrue(allowed("SUPPORT", "POST", "/api/bookings/BK-ABC/support-review"));
        assertTrue(allowed("SUPPORT", "DELETE", "/api/bookings/12"));
        assertTrue(allowed("SUPPORT", "POST", "/api/payments/5/refund"));
        assertFalse(allowed("SUPPORT", "POST", "/api/bookings/BK-ABC/admin-review"));
        assertFalse(allowed("SUPPORT", "GET", "/api/bookings/refunds/pending-admin"));
        assertFalse(allowed("SUPPORT", "DELETE", "/api/flights/1"));
    }

    @Test
    @DisplayName("Airport and aircraft-company admins run operations but not refunds or reviews")
    void operationsRoles() {
        assertTrue(allowed("AIRPORT_ADMIN", "PATCH", "/api/flight-tracking/9/gate"));
        assertTrue(allowed("AIRCRAFT_COMPANY_ADMIN", "POST", "/api/flights/aircraft"));
        assertTrue(allowed("AIRPORT_ADMIN", "GET", "/api/bookings"));
        assertFalse(allowed("AIRPORT_ADMIN", "POST", "/api/bookings/BK-ABC/support-review"));
        assertFalse(allowed("AIRCRAFT_COMPANY_ADMIN", "POST", "/api/payments/5/refund"));
    }

    // ---- input handling ----------------------------------------------------------------------

    @Test
    @DisplayName("ROLE_ prefix, case and the route form without /api are handled")
    void normalization() {
        assertTrue(allowed("ROLE_ADMIN", "DELETE", "/api/flights/1"));
        assertTrue(allowed("admin", "DELETE", "/api/flights/1"));
        assertFalse(allowed("CUSTOMER", "DELETE", "/flights/1"));
        assertFalse(allowed("CUSTOMER", "DELETE", "/API/FLIGHTS/1"));
        assertFalse(allowed("CUSTOMER", "GET", "/api/bookings/"));
        assertTrue(allowed("ADMIN", "GET", "/bookings"));
    }

    @Test
    @DisplayName("A missing or unknown role is denied on protected operations")
    void missingRole() {
        assertFalse(allowed(null, "DELETE", "/api/flights/1"));
        assertFalse(allowed("", "GET", "/api/bookings"));
        assertFalse(allowed("GUEST", "POST", "/api/payments/5/refund"));
    }
}
