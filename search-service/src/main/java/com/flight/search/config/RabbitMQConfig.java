package com.flight.search.config;

import com.flight.search.messaging.FlightCreatedEvent;
import com.flight.search.messaging.FlightDeletedEvent;
import com.flight.search.messaging.FlightUpdatedEvent;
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
    public static final String SEARCH_QUEUE = "search.events.queue";

    @Bean
    public TopicExchange flightExchange() {
        return new TopicExchange(EXCHANGE_NAME);
    }

    @Bean
    public Queue searchQueue() {
        return new Queue(SEARCH_QUEUE, true);
    }

    @Bean
    public Binding searchBinding(Queue searchQueue, TopicExchange flightExchange) {
        return BindingBuilder.bind(searchQueue).to(flightExchange).with("flight.#");
    }

    /**
     * JSON converter that maps the event class names stamped by flight-service onto this
     * service's own event classes. Without the mapping the converter throws
     * ClassNotFoundException for {@code com.flight.flight.messaging.*} and every flight event
     * is rejected. {@code flight.rescheduled} is handled like an update: the flight is re-read.
     */
    @Bean
    public MessageConverter jsonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTrustedPackages("com.flight.search.messaging", "com.flight.flight.messaging");
        typeMapper.setIdClassMapping(Map.of(
                "com.flight.flight.messaging.FlightCreatedEvent", FlightCreatedEvent.class,
                "com.flight.flight.messaging.FlightUpdatedEvent", FlightUpdatedEvent.class,
                "com.flight.flight.messaging.FlightRescheduledEvent", FlightUpdatedEvent.class,
                "com.flight.flight.messaging.FlightDeletedEvent", FlightDeletedEvent.class));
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
