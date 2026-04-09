package com.example.bigdata.service;

import com.example.bigdata.config.RabbitMQConfig;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class MessagePublisher {

    @Autowired
    private RabbitTemplate rabbitTemplate;

    public void publishCreate(String planJson) {
        Map<String, String> message = new HashMap<>();
        message.put("operation", "CREATE");
        message.put("body", planJson);

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE_NAME,
                "plan.create",
                message
        );
    }

    public void publishUpdate(String planJson) {
        Map<String, String> message = new HashMap<>();
        message.put("operation", "UPDATE");
        message.put("body", planJson);

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE_NAME,
                "plan.update",
                message
        );
    }

    public void publishDelete(String objectId) {
        Map<String, String> message = new HashMap<>();
        message.put("operation", "DELETE");
        message.put("objectId", objectId);

        rabbitTemplate.convertAndSend(
                RabbitMQConfig.EXCHANGE_NAME,
                "plan.delete",
                message
        );
    }
}