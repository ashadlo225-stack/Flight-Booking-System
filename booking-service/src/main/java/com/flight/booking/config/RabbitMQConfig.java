package com.flight.booking.config;

import com.flight.booking.messaging.CheckInCompletedEvent;
import com.flight.booking.messaging.PaymentFailedEvent;
import com.flight.booking.messaging.PaymentSuccessfulEvent;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE_NAME = "flight.exchange";
    public static final String BOOKING_QUEUE = "booking.events.queue";

    public static final String BOOKING_CREATED_ROUTING_KEY = "booking.created";
    public static final String BOOKING_CONFIRMED_ROUTING_KEY = "booking.confirmed";
    public static final String BOOKING_CANCELLED_ROUTING_KEY = "booking.cancelled";
    public static final String BOOKING_RESCHEDULED_ROUTING_KEY = "booking.rescheduled";
    public static final String BOOKING_REFUND_DENIED_ROUTING_KEY = "booking.refund.denied";
    public static final String BOOKING_FAILED_ROUTING_KEY = "booking.failed";

    @Bean
    public TopicExchange flightExchange() {
        return new TopicExchange(EXCHANGE_NAME);
    }

    @Bean
    public Queue bookingQueue() {
        return new Queue(BOOKING_QUEUE, true);
    }

    @Bean
    public Binding bookingPaymentSuccessBinding(Queue bookingQueue, TopicExchange flightExchange) {
        return BindingBuilder.bind(bookingQueue).to(flightExchange).with("payment.success");
    }

    @Bean
    public Binding bookingPaymentFailedBinding(Queue bookingQueue, TopicExchange flightExchange) {
        return BindingBuilder.bind(bookingQueue).to(flightExchange).with("payment.failed");
    }

    @Bean
    public Binding bookingCheckinBinding(Queue bookingQueue, TopicExchange flightExchange) {
        return BindingBuilder.bind(bookingQueue).to(flightExchange).with("checkin.completed");
    }

    /**
     * JSON converter that maps the event class names used by the publishing services onto
     * this service's own event classes.
     *
     * <p>Publishers stamp {@code __TypeId__} with their own fully qualified class name
     * (for example {@code com.flight.payment.messaging.PaymentSuccessfulEvent}), which does
     * not exist in this JVM. Without the mapping below the converter throws
     * {@code ClassNotFoundException} and the broker drops the message, so payment-success
     * events never confirmed a booking.</p>
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTrustedPackages(
                "com.flight.booking.messaging",
                "com.flight.payment.messaging",
                "com.flight.checkin.messaging");
        typeMapper.setIdClassMapping(Map.of(
                "com.flight.payment.messaging.PaymentSuccessfulEvent", PaymentSuccessfulEvent.class,
                "com.flight.payment.messaging.PaymentFailedEvent", PaymentFailedEvent.class,
                "com.flight.checkin.messaging.CheckInCompletedEvent", CheckInCompletedEvent.class));
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter());
        return template;
    }
}
