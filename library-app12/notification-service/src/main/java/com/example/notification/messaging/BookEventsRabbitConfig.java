package com.example.notification.messaging;

import com.example.library.common.events.BookEventsTopology;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ЛР8 — RabbitMQ з боку споживача (consumer).
 * <ul>
 *   <li>JSON → DTO з модуля common. Дозволено створювати лише класи з пакета подій (trusted packages),
 *       тобто notification-service не залежить від жодного класу catalog-service;</li>
 *   <li>черга durable з dead-letter: після вичерпаних повторів повідомлення йде в DLQ, а не губиться
 *       і не крутиться нескінченно (кількість повторів — spring.rabbitmq.listener.simple.retry в application.yml).</li>
 * </ul>
 * Ті самі exchange / черги оголошує catalog-service (з тими самими параметрами) — хто стартує першим, той і створить.
 */
@Configuration
public class BookEventsRabbitConfig {

    static final String EVENTS_PACKAGE = "com.example.library.common.events";

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper, EVENTS_PACKAGE);
    }

    @Bean
    TopicExchange bookEventsExchange() {
        return ExchangeBuilder.topicExchange(BookEventsTopology.EXCHANGE).durable(true).build();
    }

    @Bean
    Queue bookEventsQueue() {
        return QueueBuilder.durable(BookEventsTopology.QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(BookEventsTopology.DEAD_LETTER_QUEUE)
                .build();
    }

    @Bean
    Queue bookEventsDeadLetterQueue() {
        return QueueBuilder.durable(BookEventsTopology.DEAD_LETTER_QUEUE).build();
    }

    @Bean
    Binding bookEventsBinding(Queue bookEventsQueue, TopicExchange bookEventsExchange) {
        return BindingBuilder.bind(bookEventsQueue).to(bookEventsExchange).with(BookEventsTopology.BINDING_PATTERN);
    }
}
