package com.flight.invoice.config;

import com.flight.invoice.messaging.BookingCancelledEvent;
import com.flight.invoice.messaging.PaymentSuccessfulEvent;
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
    public static final String INVOICE_QUEUE = "invoice.events.queue";
    public static final String INVOICE_GENERATED_ROUTING_KEY = "invoice.generated";

    @Bean
    public TopicExchange flightExchange() {
        return new TopicExchange(EXCHANGE_NAME);
    }

    @Bean
    public Queue invoiceQueue() {
        return new Queue(INVOICE_QUEUE, true);
    }

    @Bean
    public Binding invoicePaymentBinding(Queue invoiceQueue, TopicExchange flightExchange) {
        return BindingBuilder.bind(invoiceQueue).to(flightExchange).with("payment.success");
    }

    @Bean
    public Binding invoiceCancellationBinding(Queue invoiceQueue, TopicExchange flightExchange) {
        return BindingBuilder.bind(invoiceQueue).to(flightExchange).with("booking.cancelled");
    }

    /**
     * JSON converter that maps the event class names used by the publishing services onto
     * this service's own event classes. Without it the publisher's {@code __TypeId__}
     * cannot be resolved here and the converter fails, dropping the message.
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTrustedPackages(
                "com.flight.invoice.messaging",
                "com.flight.payment.messaging",
                "com.flight.booking.messaging");
        typeMapper.setIdClassMapping(Map.of(
                "com.flight.payment.messaging.PaymentSuccessfulEvent", PaymentSuccessfulEvent.class,
                "com.flight.booking.messaging.BookingCancelledEvent", BookingCancelledEvent.class));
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
