package com.example.servicea;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class ResultListener {
    private static final Logger log = LoggerFactory.getLogger(ResultListener.class);

    private final JobStore store;
    private final ObjectMapper objectMapper;

    public ResultListener(JobStore store, ObjectMapper objectMapper) {
        this.store = store;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = RabbitConfig.RESULTS)
    public void onResult(String body, Channel channel,
                         @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        JobCompleted event;
        try {
            event = objectMapper.readValue(body, JobCompleted.class);
        } catch (Exception e) {
            log.warn("Malformed JobCompleted, dropping: {}", body, e);
            channel.basicAck(deliveryTag, false);
            return;
        }

        store.complete(event.id(), event.result(), event.completedAt());
        log.info("[A] JobCompleted received: id={}", event.id());
        channel.basicAck(deliveryTag, false);
    }
}
