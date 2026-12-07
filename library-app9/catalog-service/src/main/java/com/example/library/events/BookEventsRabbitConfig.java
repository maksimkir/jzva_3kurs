package com.example.library.events;

import com.example.library.common.events.BookEventsTopology;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * ЛР8 — RabbitMQ з боку публікатора (producer).
 * <ul>
 *   <li>повідомлення — JSON (Jackson), тіло = DTO з модуля common;</li>
 *   <li>exchange, черга і DLQ оголошуються і тут (RabbitAdmin створює їх при першому з'єднанні, якщо їх немає):
 *       тоді подія не загубиться, навіть якщо notification-service ще жодного разу не запускався.
 *       Оголошення ідемпотентне: notification-service оголошує ті самі об'єкти з тими самими параметрами.</li>
 * </ul>
 */
@Configuration
public class BookEventsRabbitConfig {

    @Bean
    MessageConverter jsonMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    TopicExchange bookEventsExchange() {
        return ExchangeBuilder.topicExchange(BookEventsTopology.EXCHANGE).durable(true).build();
    }

    @Bean
    Queue bookEventsQueue() {
        return QueueBuilder.durable(BookEventsTopology.QUEUE)
                .deadLetterExchange("")                                  // default exchange ...
                .deadLetterRoutingKey(BookEventsTopology.DEAD_LETTER_QUEUE) // ... кладе відхилене в DLQ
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
