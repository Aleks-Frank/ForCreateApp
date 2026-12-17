package com.example.serviceb;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class TaskListener {
    private static final Logger log = LoggerFactory.getLogger(TaskListener.class);
    private static final Set<String> PROCESSED_IDS = ConcurrentHashMap.newKeySet();

    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final long delayMs;

    public TaskListener(RabbitTemplate rabbitTemplate, ObjectMapper objectMapper,
                        @Value("${app.processing-delay-ms:2500}") long delayMs) {
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.delayMs = delayMs;
    }

    @RabbitListener(queues = RabbitConfig.TASKS)
    public void onTask(String body, Channel channel,
                       @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        JobCreated task;
        try {
            task = objectMapper.readValue(body, JobCreated.class);
        } catch (Exception e) {
            log.warn("Malformed task, dropping: {}", body, e);
            channel.basicAck(deliveryTag, false);
            return;
        }

        String id = task.id();
        if (PROCESSED_IDS.contains(id)) {
            log.info("[B] duplicate {}: already processed, ack without republish", id);
            channel.basicAck(deliveryTag, false);
            return;
        }

        try {
            log.info("[B] start processing id={} topic='{}'", id, task.topic());
            Thread.sleep(delayMs);

            String result = "Задача «%s» выполнена за %s с"
                    .formatted(task.topic(), String.format(Locale.ROOT, "%.1f", delayMs / 1000.0));
            JobCompleted event = new JobCompleted(id, result, Instant.now().toString());
            rabbitTemplate.convertAndSend(RabbitConfig.RESULTS, objectMapper.writeValueAsString(event), message -> {
                var props = message.getMessageProperties();
                props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
                props.setContentType("application/json");
                props.setMessageId(id);
                return message;
            });
            PROCESSED_IDS.add(id);
            log.info("[B] published JobCompleted id={}", id);

            if ("crash-before-ack".equals(task.topic())) {
                log.info("[B] crash simulation: nack(requeue=true) instead of ack");
                channel.basicNack(deliveryTag, false, true);
                return;
            }

            channel.basicAck(deliveryTag, false);
            log.info("[B] acked id={}", id);
        } catch (Exception e) {
            log.error("[B] processing failed id={}; requeue", id, e);
            channel.basicNack(deliveryTag, false, true);
        }
    }
}
