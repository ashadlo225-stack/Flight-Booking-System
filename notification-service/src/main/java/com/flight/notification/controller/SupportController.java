package com.flight.notification.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

@RestController
@RequestMapping({"/api/notifications/support", "/notifications/support"})
public class SupportController {

    private static final Logger logger = LoggerFactory.getLogger(SupportController.class);

    // Centralized In-Memory FAQ Knowledge Base Articles
    private static final List<Map<String, Object>> FAQ_DATABASE = new ArrayList<>();

    static {
        // 1. Round-Trip Booking
        Map<String, Object> faq1 = new HashMap<>();
        faq1.put("id", 1);
        faq1.put("category", "ROUND_TRIP");
        faq1.put("categoryTitle", "Round-Trip Flight Booking");
        faq1.put("question", "How do I book a round-trip flight on SkyWings?");
        faq1.put("keywords", Arrays.asList("round-trip", "round trip", "return flight", "both ways", "return date", "two way"));
        faq1.put("answer", "To book a round-trip flight:\n" +
                "1. On the Flight Dashboard, select 'Round-Trip' in the trip type selector.\n" +
                "2. Choose your origin, destination, outbound departure date, and return date.\n" +
                "3. Ensure the return date is on or after your outbound travel date.\n" +
                "4. Browse available outbound flights and click 'Select Outbound'.\n" +
                "5. Next, browse return flights and click 'Select Return'.\n" +
                "6. Your combined round-trip total will be calculated automatically.\n" +
                "7. Complete passenger details, pick seats for each leg, select your meals, and proceed to payment.");
        faq1.put("actionLink", "/flights/dashboard?tripType=ROUND_TRIP");
        faq1.put("actionLabel", "Book Round-Trip Now");
        FAQ_DATABASE.add(faq1);

        // 2. Multi-City Booking
        Map<String, Object> faq2 = new HashMap<>();
        faq2.put("id", 2);
        faq2.put("category", "MULTI_CITY");
        faq2.put("categoryTitle", "Multi-City Itineraries");
        faq2.put("question", "How can I book a multi-city connected flight itinerary?");
        faq2.put("keywords", Arrays.asList("multi-city", "multi city", "connected", "multiple flights", "add city", "legs", "stopover"));
        faq2.put("answer", "With SkyWings Multi-City booking:\n" +
                "1. Select 'Multi-City' on the Flight Dashboard.\n" +
                "2. Click '+ Add Another Flight Leg' to add up to 5 flight segments.\n" +
                "3. Enter each leg's departure airport, arrival airport, and date in chronological order.\n" +
                "4. Select an available flight for each leg.\n" +
                "5. Each passenger receives separate confirmed tickets with assigned seats and meals for every leg under one master booking reference.\n" +
                "6. Confirm the itinerary in a single checkout transaction.");
        faq2.put("actionLink", "/flights/dashboard?tripType=MULTI_CITY");
        faq2.put("actionLabel", "Plan Multi-City Trip");
        FAQ_DATABASE.add(faq2);

        // 3. Customer Food & Dietary Preferences
        Map<String, Object> faq3 = new HashMap<>();
        faq3.put("id", 3);
        faq3.put("category", "MEALS");
        faq3.put("categoryTitle", "In-Flight Dining & Food");
        faq3.put("question", "What meal and dietary options are available during flight booking?");
        faq3.put("keywords", Arrays.asList("food", "meal", "dietary", "veg", "vegetarian", "jain", "vegan", "chicken", "dining", "menu", "snack"));
        faq3.put("answer", "SkyWings provides customized dining for every passenger and flight segment:\n" +
                "• Vegetarian Royal Thali (Paneer makhani, dal tadka, jeera rice & paratha) - Complimentary\n" +
                "• Grilled Herb Chicken (Rosemary sauce & butter veggies) - Paid (₹450)\n" +
                "• Vegan Quinoa Power Bowl (Tri-color quinoa, chickpeas & avocado) - Paid (₹350)\n" +
                "• Jain Special Feast (Zero root vegetables, onion, or garlic) - Complimentary\n" +
                "• Gluten-Free Platter (Steamed millet bowl with grilled tofu & fruit) - Paid (₹400)\n" +
                "• Kids Junior Snack Box (Cheese sandwich, cookies & fruit juice) - Paid (₹250)\n" +
                "• No Meal Service (Opt out of food service) - Complimentary\n\n" +
                "Meals are chosen individually for each passenger on each flight leg during Step 3 of checkout.");
        faq3.put("actionLink", "/flights/dashboard");
        faq3.put("actionLabel", "Explore Flights & Meals");
        FAQ_DATABASE.add(faq3);

        // 4. 8-Hour Departure Cutoff Policy
        Map<String, Object> faq4 = new HashMap<>();
        faq4.put("id", 4);
        faq4.put("category", "CUTOFF");
        faq4.put("categoryTitle", "Booking Cutoff Policy (8 Hours)");
        faq4.put("question", "What is the 8-hour flight departure cutoff rule?");
        faq4.put("keywords", Arrays.asList("cutoff", "8 hours", "8 hrs", "minimum time", "booking closed", "timing", "restriction", "deadline", "late booking"));
        faq4.put("answer", "Policy Restriction:\n" +
                "To ensure passenger manifest validation, catering provisioning, and airline safety clearance, new flight bookings must be completed at least 8 hours prior to the scheduled departure time.\n\n" +
                "• Flights departing within 8 hours are automatically hidden from customer search results.\n" +
                "• Direct API requests attempting to book past the cutoff are strictly rejected by the booking service.\n" +
                "• Existing bookings can still be managed, checked in, or viewed regardless of the cutoff.");
        faq4.put("actionLink", "/flights/dashboard");
        faq4.put("actionLabel", "Search Available Flights");
        FAQ_DATABASE.add(faq4);

        // 5. Weekly Flight Schedules
        Map<String, Object> faq5 = new HashMap<>();
        faq5.put("id", 5);
        faq5.put("category", "SCHEDULES");
        faq5.put("categoryTitle", "Flight Schedules (Daily vs Specific Days)");
        faq5.put("question", "How can I check if a flight operates daily or on specific days?");
        faq5.put("keywords", Arrays.asList("schedule", "daily", "specific day", "operating days", "frequency", "weekly", "days of week", "runs"));
        faq5.put("answer", "SkyWings operates flights under two scheduling configurations:\n" +
                "1. Operates Daily (Mon–Sun): Major trunk sectors (e.g. Chennai ⇄ Delhi, Delhi ⇄ Mumbai, Mumbai ⇄ Bangalore) operate 7 days a week.\n" +
                "2. Specific Operating Days: Specialized regional or peak services run on designated days (e.g., 'Mon, Wed, Fri' or 'Weekends Only: Sat, Sun').\n\n" +
                "Each flight card on your dashboard prominently displays a recurrence badge ('🗓️ Daily' or '⚡ Specific Days') along with its exact operating schedule.");
        faq5.put("actionLink", "/flights/dashboard");
        faq5.put("actionLabel", "Check Flight Schedules");
        FAQ_DATABASE.add(faq5);

        // 6. Cancellations & Refunds
        Map<String, Object> faq6 = new HashMap<>();
        faq6.put("id", 6);
        faq6.put("category", "CANCELLATION");
        faq6.put("categoryTitle", "Cancellations & Refunds");
        faq6.put("question", "How do I cancel my booking and request a refund?");
        faq6.put("keywords", Arrays.asList("cancel", "cancellation", "refund", "money back", "cancel booking", "ticket refund", "reimbursement"));
        faq6.put("answer", "To cancel a booking:\n" +
                "1. Go to 'My Bookings' from the top navbar or sidebar.\n" +
                "2. Find your active reservation by PNR reference.\n" +
                "3. Click 'Cancel Booking' on the ticket card.\n" +
                "4. Confirm the cancellation prompt.\n" +
                "5. The system releases your seat hold, updates your booking status to CANCELLED, and initiates an automated refund to your original payment method within 5–7 business days.\n" +
                "6. A cancellation confirmation email and SMS notification will be dispatched immediately.");
        faq6.put("actionLink", "/tickets/my-tickets");
        faq6.put("actionLabel", "Manage My Bookings");
        FAQ_DATABASE.add(faq6);

        // 7. Payments & Tax Invoices
        Map<String, Object> faq7 = new HashMap<>();
        faq7.put("id", 7);
        faq7.put("category", "PAYMENTS");
        faq7.put("categoryTitle", "Payments & GST Tax Invoices");
        faq7.put("question", "What payment methods are supported and how do I download my GST invoice?");
        faq7.put("keywords", Arrays.asList("payment", "pay", "card", "upi", "net banking", "invoice", "gst", "receipt", "bill", "tax"));
        faq7.put("answer", "Payment Information:\n" +
                "• We accept all major Credit/Debit Cards (Visa, MasterCard, RuPay), UPI (Google Pay, PhonePe, Paytm), and Net Banking across all Indian and international banks.\n" +
                "• All transactions are secured using 256-bit SSL encryption.\n\n" +
                "Tax Invoices:\n" +
                "• Once payment succeeds, an official GST Tax Invoice is generated.\n" +
                "• You can download the formatted PDF invoice anytime from the booking confirmation screen or 'My Bookings'.\n" +
                "• A copy is also sent to your registered email address.");
        faq7.put("actionLink", "/tickets/my-tickets");
        faq7.put("actionLabel", "View Invoices & Bookings");
        FAQ_DATABASE.add(faq7);

        // 8. Web Check-in & Boarding Pass
        Map<String, Object> faq8 = new HashMap<>();
        faq8.put("id", 8);
        faq8.put("category", "CHECKIN");
        faq8.put("categoryTitle", "Web Check-In & Boarding Passes");
        faq8.put("question", "When can I check in online and get my boarding pass?");
        faq8.put("keywords", Arrays.asList("check in", "checkin", "web check in", "boarding pass", "barcode", "gate", "terminal", "seat"));
        faq8.put("answer", "Web Check-In Procedure:\n" +
                "• Online check-in opens 48 hours prior to flight departure and closes 60 minutes before takeoff.\n" +
                "• Go to 'My Bookings', find your flight, and click 'Web Check-In / Boarding Pass'.\n" +
                "• Your digital boarding pass will be generated with assigned seat, gate, terminal, and scannable barcode.\n" +
                "• You can save the pass to your mobile phone or print a physical copy for airport security.");
        faq8.put("actionLink", "/tickets/my-tickets");
        faq8.put("actionLabel", "Get Boarding Pass");
        FAQ_DATABASE.add(faq8);

        // 9. Flight Radar & Live Airspace Tracking
        Map<String, Object> faq9 = new HashMap<>();
        faq9.put("id", 9);
        faq9.put("category", "TRACKING");
        faq9.put("categoryTitle", "Live Flight Radar & Radar Tracking");
        faq9.put("question", "How can I track flights in real-time on SkyWings Radar?");
        faq9.put("keywords", Arrays.asList("radar", "tracking", "live", "map", "flight status", "delay", "altitude", "speed", "where is my flight"));
        faq9.put("answer", "SkyWings Live Flight Radar:\n" +
                "• Click 'Live Radar' in the top navbar.\n" +
                "• View real-time airborne positions, aircraft models, altitude, speed, and heading across domestic and international sectors.\n" +
                "• Click any flying aircraft icon to inspect its flight number, route, departure/arrival times, and current status.");
        faq9.put("actionLink", "/tracking/live-radar");
        faq9.put("actionLabel", "Open Live Radar");
        FAQ_DATABASE.add(faq9);

        // 10. Managing Profile & Passport
        Map<String, Object> faq10 = new HashMap<>();
        faq10.put("id", 10);
        faq10.put("category", "PROFILE");
        faq10.put("categoryTitle", "Profile & Passport Details");
        faq10.put("question", "How do I update my personal information and passport details?");
        faq10.put("keywords", Arrays.asList("profile", "passport", "account", "name", "phone", "email", "frequent flyer", "tier"));
        faq10.put("answer", "To manage your account:\n" +
                "1. Click your profile avatar in the navbar and select 'My Profile'.\n" +
                "2. View and update your full name, mobile number, emergency contact, nationality, and passport number.\n" +
                "3. Stored details auto-populate future flight bookings for rapid checkout.");
        faq10.put("actionLink", "/profile");
        faq10.put("actionLabel", "Edit Profile");
        FAQ_DATABASE.add(faq10);
    }

    // NOTE: support tickets used to be kept in an in-memory list here, which made them
    // invisible to the support desk and lost on every restart. Ticket creation, listing,
    // replies, status changes and assignment now live in SupportTicketController /
    // SupportTicketService and are persisted in the database.

    // GET /api/notifications/support/faq
    @GetMapping("/faq")
    public ResponseEntity<List<Map<String, Object>>> getAllFaqs() {
        return ResponseEntity.ok(FAQ_DATABASE);
    }

    // GET /api/notifications/support/topics
    @GetMapping("/topics")
    public ResponseEntity<List<Map<String, String>>> getTopics() {
        List<Map<String, String>> topics = Arrays.asList(
                createTopic("ROUND_TRIP", "Round-Trip Flights", "How to select return dates and combine fares"),
                createTopic("MULTI_CITY", "Multi-City Itineraries", "Connecting multiple flight segments in one booking"),
                createTopic("MEALS", "In-Flight Dining & Meals", "Vegetarian, Jain, Vegan, Kids & paid meal options"),
                createTopic("CUTOFF", "8-Hour Booking Cutoff", "Minimum 8-hour departure restriction policy"),
                createTopic("SCHEDULES", "Daily & Weekly Schedules", "Daily services vs specific operating day flights"),
                createTopic("CANCELLATION", "Cancellations & Refunds", "Policy, refund timelines, and PNR cancellation"),
                createTopic("PAYMENTS", "Payments & GST Invoices", "Payment gateways, cards, UPI & PDF tax invoice"),
                createTopic("CHECKIN", "Check-in & Boarding Pass", "Online check-in rules and digital barcode pass"),
                createTopic("TRACKING", "Live Flight Radar", "Real-time aircraft tracking & flight status")
        );
        return ResponseEntity.ok(topics);
    }

    private Map<String, String> createTopic(String id, String title, String description) {
        Map<String, String> m = new HashMap<>();
        m.put("id", id);
        m.put("title", title);
        m.put("description", description);
        return m;
    }

    // POST /api/notifications/support/chat
    @PostMapping("/chat")
    public ResponseEntity<Map<String, Object>> handleCustomerChat(@RequestBody Map<String, Object> request) {
        String query = Optional.ofNullable(request.get("message")).map(Object::toString).orElse("").trim().toLowerCase();
        String category = Optional.ofNullable(request.get("category")).map(Object::toString).orElse("");
        String userName = Optional.ofNullable(request.get("userName")).map(Object::toString).orElse("Valued Customer");

        logger.info("Customer support query received from user {}: {}", userName, query);

        // Find best match in knowledge base
        Map<String, Object> bestMatch = null;
        int maxScore = 0;

        for (Map<String, Object> faq : FAQ_DATABASE) {
            int score = 0;
            String q = ((String) faq.get("question")).toLowerCase();
            String cat = ((String) faq.get("category")).toLowerCase();
            List<String> keywords = (List<String>) faq.get("keywords");

            if (!category.isEmpty() && cat.equalsIgnoreCase(category)) {
                score += 5;
            }

            if (q.contains(query) || query.contains(q)) {
                score += 10;
            }

            for (String kw : keywords) {
                if (query.contains(kw.toLowerCase())) {
                    score += 3;
                }
            }

            // Word token matching
            String[] queryTokens = query.split("\\s+");
            for (String token : queryTokens) {
                if (token.length() > 2) {
                    if (q.contains(token)) score += 2;
                    for (String kw : keywords) {
                        if (kw.toLowerCase().contains(token)) score += 2;
                    }
                }
            }

            if (score > maxScore) {
                maxScore = score;
                bestMatch = faq;
            }
        }

        Map<String, Object> response = new HashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());

        if (bestMatch != null && maxScore >= 2) {
            response.put("answered", true);
            response.put("answer", bestMatch.get("answer"));
            response.put("matchedTopic", bestMatch.get("categoryTitle"));
            response.put("question", bestMatch.get("question"));
            response.put("actionLink", bestMatch.get("actionLink"));
            response.put("actionLabel", bestMatch.get("actionLabel"));
            response.put("confidence", "HIGH");
        } else {
            // General assistant greeting or helpful fallback
            response.put("answered", false);
            response.put("confidence", "LOW");
            response.put("answer", "Hello " + userName + "! I couldn't find an exact match for your inquiry in our FAQ knowledge base.\n\n" +
                    "You can:\n" +
                    "1. Click on one of the suggested topics below (Round-Trip, Multi-City, Meals, 8-Hour Cutoff, Cancellations, or Refunds).\n" +
                    "2. Or click 'Contact Support / Raise Ticket' to immediately connect with our 24x7 customer assistance desk.");
            response.put("suggestedActions", Arrays.asList(
                    "How to book round-trip flights?",
                    "What meals are available for each passenger?",
                    "Explain the 8-hour departure booking restriction",
                    "How do I cancel my booking and get a refund?"
            ));
        }

        return ResponseEntity.ok(response);
    }

    // Ticket endpoints (POST /tickets, GET /tickets, GET /tickets/{reference}, replies,
    // status changes, assignment, dashboard counts) are served by SupportTicketController.
}
