package com.flight.notification.util;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

public class EmailTemplateBuilder {

    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a");

    private static String formatTime(LocalDateTime time) {
        if (time == null) return "N/A";
        try {
            return time.format(FORMATTER);
        } catch (Exception e) {
            return time.toString();
        }
    }

    private static String baseTemplate(String title, String statusColor, String statusText, String greeting, String bodyContent, String cardContent, String actionText) {
        return "<!DOCTYPE html>\n" +
                "<html>\n" +
                "<head>\n" +
                "    <meta charset=\"UTF-8\">\n" +
                "    <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">\n" +
                "    <title>" + title + "</title>\n" +
                "    <style>\n" +
                "        body { font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; background-color: #f4f6f9; margin: 0; padding: 0; color: #333333; }\n" +
                "        .container { max-width: 600px; margin: 20px auto; background-color: #ffffff; border-radius: 8px; overflow: hidden; box-shadow: 0 4px 12px rgba(0,0,0,0.08); }\n" +
                "        .header { background: linear-gradient(135deg, #1e3c72 0%, #2a5298 100%); color: #ffffff; padding: 30px 25px; text-align: center; }\n" +
                "        .header h1 { margin: 0; font-size: 24px; font-weight: 700; letter-spacing: 1px; }\n" +
                "        .header p { margin: 5px 0 0 0; font-size: 13px; opacity: 0.85; text-transform: uppercase; letter-spacing: 1.5px; }\n" +
                "        .content { padding: 30px 25px; }\n" +
                "        .title-badge { display: inline-block; background-color: " + statusColor + "; color: #ffffff; padding: 6px 14px; border-radius: 20px; font-size: 12px; font-weight: 600; text-transform: uppercase; margin-bottom: 15px; }\n" +
                "        .greeting { font-size: 18px; font-weight: 600; margin-bottom: 15px; color: #1e3c72; }\n" +
                "        .message-body { font-size: 14px; line-height: 1.6; color: #555555; margin-bottom: 25px; }\n" +
                "        .card { background-color: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 20px; margin-bottom: 25px; }\n" +
                "        .card-header { font-size: 14px; font-weight: 700; color: #1e3c72; text-transform: uppercase; letter-spacing: 0.5px; border-bottom: 1px solid #e2e8f0; padding-bottom: 10px; margin-bottom: 15px; }\n" +
                "        .info-row { display: flex; justify-content: space-between; margin-bottom: 8px; font-size: 14px; }\n" +
                "        .info-label { color: #64748b; font-weight: 500; }\n" +
                "        .info-value { color: #0f172a; font-weight: 600; }\n" +
                "        .action-box { background-color: #eff6ff; border-left: 4px solid #3b82f6; padding: 12px 15px; border-radius: 0 6px 6px 0; font-size: 13px; color: #1e40af; margin-bottom: 25px; line-height: 1.5; }\n" +
                "        .support { font-size: 13px; color: #64748b; margin-top: 20px; text-align: center; border-top: 1px solid #f1f5f9; padding-top: 20px; }\n" +
                "        .support a { color: #2563eb; text-decoration: none; font-weight: 600; }\n" +
                "        .footer { background-color: #0f172a; color: #94a3b8; text-align: center; padding: 20px; font-size: 12px; }\n" +
                "        .footer p { margin: 4px 0; }\n" +
                "    </style>\n" +
                "</head>\n" +
                "<body>\n" +
                "    <div class=\"container\">\n" +
                "        <div class=\"header\">\n" +
                "            <h1>✈ SKYWINGS AIRLINES</h1>\n" +
                "            <p>Premium Airline Services</p>\n" +
                "        </div>\n" +
                "        <div class=\"content\">\n" +
                "            <span class=\"title-badge\">" + statusText + "</span>\n" +
                "            <div class=\"greeting\">" + greeting + "</div>\n" +
                "            <div class=\"message-body\">" + bodyContent + "</div>\n" +
                "            " + cardContent + "\n" +
                "            " + (actionText != null && !actionText.isEmpty() ? "<div class=\"action-box\">" + actionText + "</div>" : "") + "\n" +
                "            <div class=\"support\">\n" +
                "                Need assistance? Contact our 24/7 Support Desk at <a href=\"mailto:support@flightbooking.com\">support@flightbooking.com</a>\n" +
                "            </div>\n" +
                "        </div>\n" +
                "        <div class=\"footer\">\n" +
                "            <p>&copy; 2026 SkyWings Airlines. All rights reserved.</p>\n" +
                "            <p>Thank you for choosing SkyWings Airlines for your journey.</p>\n" +
                "        </div>\n" +
                "    </div>\n" +
                "</body>\n" +
                "</html>";
    }

    public static String buildWelcomeTemplate(String fullName, String email) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Account Information</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Account Name:</span><span class=\"info-value\">" + fullName + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Registered Email:</span><span class=\"info-value\">" + email + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Status:</span><span class=\"info-value\" style=\"color: #16a34a;\">Active / Verified</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Welcome to Flight Booking System",
                "#16a34a",
                "ACCOUNT READY",
                "Dear " + fullName + ",",
                "Welcome to Flight Booking System! Your customer account has been created and is ready for booking domestic and international flights.",
                card,
                "💡 <strong>Pro Tip:</strong> You can now search for flights, hold your favorite seats, and check-in online seamlessly."
        );
    }

    public static String buildPasswordResetTemplate(String recipient, String resetToken) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Security Verification Code</div>\n" +
                "    <div style=\"text-align: center; padding: 15px 0;\">\n" +
                "        <span style=\"font-size: 28px; font-weight: 800; letter-spacing: 6px; color: #1e3c72; background-color: #e2e8f0; padding: 10px 20px; border-radius: 6px;\">" + resetToken + "</span>\n" +
                "    </div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Valid For:</span><span class=\"info-value\">15 Minutes</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Password Reset Request",
                "#d97706",
                "PASSWORD RESET",
                "Hello,",
                "We received a request to reset the password for your Flight Booking System account. Please use the verification token below to complete the reset.",
                card,
                "⚠️ <strong>Security Notice:</strong> If you did not initiate this request, please ignore this email or contact support immediately."
        );
    }

    public static String buildBookingConfirmedTemplate(String passengerName, String bookingRef, String flightNum, String origin, String destination, String seatNum, Double amount, LocalDateTime depTime) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Flight Reservation Details</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Booking Reference:</span><span class=\"info-value\">" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Route:</span><span class=\"info-value\">" + origin + " &rarr; " + destination + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Seat Assigned:</span><span class=\"info-value\">" + seatNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Departure Time:</span><span class=\"info-value\">" + formatTime(depTime) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Total Fare Paid:</span><span class=\"info-value\" style=\"color: #16a34a;\">&#8377; " + String.format("%.2f", amount) + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Booking Confirmed – " + flightNum,
                "#16a34a",
                "CONFIRMED",
                "Dear " + passengerName + ",",
                "Your flight reservation is confirmed! We look forward to welcoming you onboard.",
                card,
                "✈️ <strong>Check-in Reminder:</strong> Web check-in opens 48 hours prior to scheduled departure."
        );
    }

    public static String buildPaymentSuccessfulTemplate(String passengerName, String paymentRef, String bookingRef, Double amount, String method) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Transaction Receipt</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Payment Reference:</span><span class=\"info-value\">" + paymentRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Booking Reference:</span><span class=\"info-value\">" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Amount Paid:</span><span class=\"info-value\" style=\"color: #16a34a;\">&#8377; " + String.format("%.2f", amount) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Payment Method:</span><span class=\"info-value\">" + method + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Status:</span><span class=\"info-value\" style=\"color: #16a34a;\">SUCCESS</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Payment Successful – " + bookingRef,
                "#16a34a",
                "PAYMENT SUCCESSFUL",
                "Dear " + passengerName + ",",
                "Your payment transaction has been processed successfully. An electronic invoice has been generated for your records.",
                card,
                "📄 A copy of your official GST/Tax invoice is available under your user dashboard."
        );
    }

    public static String buildPaymentFailedTemplate(String passengerName, String paymentRef, String bookingRef, Double amount, String reason) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Payment Attempt Details</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Payment Reference:</span><span class=\"info-value\">" + paymentRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Booking Reference:</span><span class=\"info-value\">" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Amount:</span><span class=\"info-value\">&#8377; " + String.format("%.2f", amount != null ? amount : 0.0) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Status:</span><span class=\"info-value\" style=\"color: #dc2626;\">FAILED</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Reason:</span><span class=\"info-value\">" + (reason != null ? reason : "Payment declined") + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Payment Failed – " + bookingRef,
                "#dc2626",
                "PAYMENT FAILED",
                "Dear " + passengerName + ",",
                "We could not complete the payment for booking <strong>" + bookingRef + "</strong>. Your booking has not been confirmed and no ticket has been issued.",
                card,
                "🔁 You can retry the payment from your SkyWings booking summary. If the amount was debited, it will be reversed by your bank."
        );
    }

    public static String buildBookingCancelledTemplate(String passengerName, String bookingRef, String flightNum, Double originalFare, Integer refundPercent, Double refundAmount) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Cancellation & Refund Breakdown</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Booking Reference:</span><span class=\"info-value\">" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Original Fare:</span><span class=\"info-value\">&#8377; " + String.format("%.2f", originalFare) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Refund Policy Applied:</span><span class=\"info-value\">" + refundPercent + "% Refund</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Refund Amount Credited:</span><span class=\"info-value\" style=\"color: #16a34a;\">&#8377; " + String.format("%.2f", refundAmount) + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Booking Cancellation Confirmed – " + bookingRef,
                "#dc2626",
                "CANCELLED",
                "Dear " + passengerName + ",",
                "As per your request, booking <strong>" + bookingRef + "</strong> for flight <strong>" + flightNum + "</strong> has been cancelled.",
                card,
                "💳 <strong>Refund Notice:</strong> The refund amount of &#8377; " + String.format("%.2f", refundAmount) + " has been initiated to your original payment method and will reflect in 3-5 business days."
        );
    }

    public static String buildRefundProcessedTemplate(String passengerName, String bookingRef, Double refundAmount, String paymentRef) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Refund Confirmation</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Booking Reference:</span><span class=\"info-value\">" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Payment Reference:</span><span class=\"info-value\">" + paymentRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Refund Amount:</span><span class=\"info-value\" style=\"color: #16a34a;\">&#8377; " + String.format("%.2f", refundAmount) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Refund Status:</span><span class=\"info-value\" style=\"color: #16a34a;\">SETTLED</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Refund Processed – " + bookingRef,
                "#16a34a",
                "REFUND PROCESSED",
                "Dear " + passengerName + ",",
                "Your refund for booking <strong>" + bookingRef + "</strong> has been settled.",
                card,
                "Bank transaction reference will appear on your card/bank statement."
        );
    }

    public static String buildFlightRescheduledTemplate(String passengerName, String flightNum, String origin, String destination, LocalDateTime oldDep, LocalDateTime newDep) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Schedule Change Details</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Route:</span><span class=\"info-value\">" + origin + " &rarr; " + destination + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Original Departure:</span><span class=\"info-value\" style=\"text-decoration: line-through; color: #94a3b8;\">" + formatTime(oldDep) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">New Departure:</span><span class=\"info-value\" style=\"color: #d97706;\">" + formatTime(newDep) + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Flight Schedule Update – " + flightNum,
                "#d97706",
                "RESCHEDULED",
                "Dear " + passengerName + ",",
                "We are writing to inform you of an operational change to your flight schedule for <strong>" + flightNum + "</strong>.",
                card,
                "🕒 Please arrive at the airport terminal at least 2 hours before the revised departure time."
        );
    }

    public static String buildFlightDelayedTemplate(String passengerName, String flightNum, String origin, String destination, Integer delayMin, String reason, LocalDateTime newDep) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Delay Information</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Route:</span><span class=\"info-value\">" + origin + " &rarr; " + destination + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Delay Duration:</span><span class=\"info-value\" style=\"color: #dc2626;\">" + delayMin + " Minutes</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Estimated Departure:</span><span class=\"info-value\">" + formatTime(newDep) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Reason:</span><span class=\"info-value\">" + (reason != null ? reason : "Operational / ATC constraints") + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Flight Delay Notification – " + flightNum,
                "#dc2626",
                "DELAYED",
                "Dear " + passengerName + ",",
                "We regret to inform you that flight <strong>" + flightNum + "</strong> from " + origin + " to " + destination + " has been delayed.",
                card,
                "ℹ️ Please monitor live airport display screens for real-time boarding updates."
        );
    }

    public static String buildGateChangedTemplate(String passengerName, String flightNum, String oldGate, String newGate, String terminal) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Boarding Gate Update</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Terminal:</span><span class=\"info-value\">" + (terminal != null ? terminal : "Main Terminal") + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Previous Gate:</span><span class=\"info-value\" style=\"text-decoration: line-through; color: #94a3b8;\">" + (oldGate != null ? oldGate : "TBD") + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">NEW BOARDING GATE:</span><span class=\"info-value\" style=\"font-size: 18px; color: #2563eb;\">" + newGate + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Gate Change Notification – " + flightNum,
                "#2563eb",
                "GATE CHANGED",
                "Dear " + passengerName + ",",
                "The boarding gate for your flight <strong>" + flightNum + "</strong> has been changed. Please proceed to the new boarding gate.",
                card,
                "🚶‍♂️ Please proceed immediately to <strong>Gate " + newGate + "</strong> for boarding."
        );
    }

    public static String buildFlightDepartedTemplate(String passengerName, String flightNum, String origin, String destination, String gate, LocalDateTime actualDepTime) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Departure Confirmation</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Origin:</span><span class=\"info-value\">" + origin + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Destination:</span><span class=\"info-value\">" + destination + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Departed At:</span><span class=\"info-value\" style=\"color: #16a34a;\">" + formatTime(actualDepTime) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Departure Gate:</span><span class=\"info-value\">" + (gate != null ? gate : "N/A") + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Flight Departure Update – " + flightNum,
                "#16a34a",
                "AIRBORNE / DEPARTED",
                "Dear " + passengerName + ",",
                "Flight <strong>" + flightNum + "</strong> has departed from " + origin + " and is en route to " + destination + ".",
                card,
                "🛰️ You can track the real-time flight position using our public live flight tracking system."
        );
    }

    public static String buildFlightArrivedTemplate(String passengerName, String flightNum, String origin, String destination, String gate, LocalDateTime actualArrTime) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Arrival Information</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Landed At:</span><span class=\"info-value\">" + destination + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Arrival Time:</span><span class=\"info-value\" style=\"color: #16a34a;\">" + formatTime(actualArrTime) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Arrival Gate:</span><span class=\"info-value\">" + (gate != null ? gate : "Arrivals") + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Flight Arrival Notification – " + flightNum,
                "#16a34a",
                "LANDED / ARRIVED",
                "Dear " + passengerName + ",",
                "Flight <strong>" + flightNum + "</strong> has successfully landed at " + destination + ". Welcome to your destination!",
                card,
                "🧳 Please check the airport carousel screens for your checked baggage belt number."
        );
    }

    public static String buildFlightCancelledTemplate(String passengerName, String flightNum, String origin, String destination, String reason) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Cancellation Details</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Route:</span><span class=\"info-value\">" + origin + " &rarr; " + destination + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Reason:</span><span class=\"info-value\">" + (reason != null ? reason : "Operational / Adverse weather reasons") + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Status:</span><span class=\"info-value\" style=\"color: #dc2626;\">CANCELLED</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Important Flight Cancellation Notice – " + flightNum,
                "#dc2626",
                "FLIGHT CANCELLED",
                "Dear " + passengerName + ",",
                "We sincerely apologize that flight <strong>" + flightNum + "</strong> from " + origin + " to " + destination + " has been cancelled.",
                card,
                "🔄 You are eligible for a 100% full refund or free rebooking on the next available flight. Please contact support or visit your customer dashboard."
        );
    }

    public static String buildRefundRequestTemplate(String passengerName, String bookingRef, Double requestedAmount, String reason) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Refund Request Tracking</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Booking Reference:</span><span class=\"info-value\">" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Requested Amount:</span><span class=\"info-value\" style=\"color: #d97706;\">&#8377; " + String.format("%.2f", requestedAmount != null ? requestedAmount : 0.0) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Reason:</span><span class=\"info-value\">" + (reason != null ? reason : "Customer Cancellation") + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Status:</span><span class=\"info-value\" style=\"color: #d97706;\">PENDING AUDIT</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Refund Request Acknowledged – " + bookingRef,
                "#d97706",
                "REFUND REQUESTED",
                "Dear " + passengerName + ",",
                "We have received your refund request for booking <strong>" + bookingRef + "</strong>. Our financial audit team is currently verifying the reservation.",
                card,
                "⏳ <strong>Audit Timeline:</strong> Review decisions are completed within 24–48 hours. A formal decision notice has been attached."
        );
    }

    public static String buildRefundDeniedTemplate(String passengerName, String bookingRef, String reason) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Refund Decision Notice</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Booking Reference:</span><span class=\"info-value\">" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Decision:</span><span class=\"info-value\" style=\"color: #dc2626;\">REJECTED / DENIED</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Reason:</span><span class=\"info-value\">" + (reason != null ? reason : "Cancellation falls outside refund eligibility window") + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Refund Request Update – " + bookingRef,
                "#dc2626",
                "REFUND REJECTED",
                "Dear " + passengerName + ",",
                "We have completed the audit for your refund request on booking <strong>" + bookingRef + "</strong>. Regrettably, this reservation does not qualify for refund.",
                card,
                "ℹ️ Please refer to the attached formal Decision Notice PDF for tariff clause details."
        );
    }

    public static String buildTaxInvoiceTemplate(String passengerName, String bookingRef, String flightNum, Double totalAmount) {
        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Official GST Tax Invoice Details</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Invoice Number:</span><span class=\"info-value\">INV-" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Booking Reference:</span><span class=\"info-value\">" + bookingRef + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Flight Number:</span><span class=\"info-value\">" + flightNum + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">Total Paid:</span><span class=\"info-value\" style=\"color: #16a34a;\">&#8377; " + String.format("%.2f", totalAmount != null ? totalAmount : 0.0) + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">GSTIN:</span><span class=\"info-value\">07AAACS1429B1Z1</span></div>\n" +
                "</div>";

        return baseTemplate(
                "Official Tax Invoice – " + bookingRef,
                "#16a34a",
                "TAX INVOICE ISSUED",
                "Dear " + passengerName + ",",
                "Thank you for booking with SkyWings. Your official Tax Invoice has been generated in accordance with GST regulations and is attached to this email.",
                card,
                "📄 A copy of your PDF Tax Invoice is also retrievable anytime from your SkyWings portal."
        );
    }

    public static String buildOperationsReportTemplate(Map<String, Object> data) {
        String totalFlights = String.valueOf(data.getOrDefault("totalFlights", "0"));
        String activeFlights = String.valueOf(data.getOrDefault("activeFlights", "0"));
        String scheduledFlights = String.valueOf(data.getOrDefault("scheduledFlights", "0"));
        String cancelledFlights = String.valueOf(data.getOrDefault("cancelledFlights", "0"));
        String totalCustomers = String.valueOf(data.getOrDefault("totalCustomers", "0"));
        String totalBookings = String.valueOf(data.getOrDefault("totalBookings", "0"));
        String totalRevenue = String.valueOf(data.getOrDefault("totalRevenue", "0.00"));
        String pendingPayments = String.valueOf(data.getOrDefault("pendingPayments", "0"));

        String card = "<div class=\"card\">\n" +
                "    <div class=\"card-header\">Operational Metrics Summary</div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">✈ Total Flights:</span><span class=\"info-value\">" + totalFlights + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">🟢 Active Flights:</span><span class=\"info-value\" style=\"color: #16a34a;\">" + activeFlights + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">🟡 Scheduled Flights:</span><span class=\"info-value\" style=\"color: #d97706;\">" + scheduledFlights + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">🔴 Cancelled Flights:</span><span class=\"info-value\" style=\"color: #dc2626;\">" + cancelledFlights + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">👥 Total Customers:</span><span class=\"info-value\" style=\"color: #4f46e5;\">" + totalCustomers + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">🎫 Total Bookings:</span><span class=\"info-value\" style=\"color: #7c3aed;\">" + totalBookings + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">💰 Total Revenue:</span><span class=\"info-value\" style=\"color: #059669;\">&#8377; " + totalRevenue + "</span></div>\n" +
                "    <div class=\"info-row\"><span class=\"info-label\">💳 Pending Payments:</span><span class=\"info-value\" style=\"color: #ea580c;\">" + pendingPayments + "</span></div>\n" +
                "</div>";

        return baseTemplate(
                "SkyWings Operations & Analytics Report",
                "#1e3c72",
                "OPERATIONS REPORT",
                "Dear Administrator,",
                "Here is the executive flight operations & revenue analytics report. The official PDF report document is attached.",
                card,
                "📊 Real-time snapshot verified from SkyWings centralized flight operations clusters."
        );
    }
}
