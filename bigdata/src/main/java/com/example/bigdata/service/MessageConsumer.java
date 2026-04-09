package com.example.bigdata.service;

import com.example.bigdata.config.RabbitMQConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class MessageConsumer {

    @RabbitListener(queues = RabbitMQConfig.QUEUE_NAME)
    public void receiveMessage(Map<String, String> message) {
        String operation = message.get("operation");

        switch (operation) {
            case "CREATE":
                System.out.println(">>> CREATE received. Body: " + message.get("body").substring(0, 50) + "...");
                // TODO: Index to Elasticsearch (Step 3)
                break;
            case "UPDATE":
                System.out.println(">>> UPDATE received. Body: " + message.get("body").substring(0, 50) + "...");
                // TODO: Update in Elasticsearch (Step 3)
                break;
            case "DELETE":
                System.out.println(">>> DELETE received. ObjectId: " + message.get("objectId"));
                // TODO: Delete from Elasticsearch (Step 3)
                break;
            default:
                System.out.println(">>> Unknown operation: " + operation);
        }
    }
}