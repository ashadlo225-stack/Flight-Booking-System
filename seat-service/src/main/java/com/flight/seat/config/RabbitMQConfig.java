package com.flight.seat.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    public static final String EXCHANGE_NAME = "flight.exchange";
    public static final String SEAT_QUEUE = "seat.events.queue";
    public static final String FLIGHT_CREATED_QUEUE = "seat.flight.created.queue";
    public static final String FLIGHT_CREATED_ROUTING_KEY = "flight.created";

    public static final String SEAT_HELD_ROUTING_KEY = "seat.held";
    public static final String SEAT_BOOKED_ROUTING_KEY = "seat.booked";
    public static final String SEAT_RELEASED_ROUTING_KEY = "seat.released";

    @Bean
    public TopicExchange flightExchange() {
        return new TopicExchange(EXCHANGE_NAME);
    }

    @Bean
    public Queue seatQueue() {
        return new Queue(SEAT_QUEUE, true);
    }

    @Bean
    public Binding seatBinding(Queue seatQueue, TopicExchange flightExchange) {
        return BindingBuilder.bind(seatQueue).to(flightExchange).with("booking.cancelled");
    }

    @Bean
    public Queue flightCreatedQueue() {
        return new Queue(FLIGHT_CREATED_QUEUE, true);
    }

    /**
     * New flight instances receive their seat inventory as soon as flight-service
     * announces them, so a flight is bookable without waiting for the first seat
     * map request.
     */
    @Bean
    public Binding flightCreatedBinding(Queue flightCreatedQueue, TopicExchange flightExchange) {
        return BindingBuilder.bind(flightCreatedQueue).to(flightExchange).with(FLIGHT_CREATED_ROUTING_KEY);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        // Publishers live in other services, so the __TypeId__ header names their
        // event classes, which do not exist on this classpath. Use the listener
        // method's parameter type instead of failing to load the remote class.
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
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
