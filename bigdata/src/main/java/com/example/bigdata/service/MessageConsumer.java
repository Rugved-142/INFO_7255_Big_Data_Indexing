package com.example.bigdata.service;

import com.example.bigdata.config.RabbitMQConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class MessageConsumer {

    @Autowired
    private ElasticsearchIndexService elasticsearchIndexService;

    @RabbitListener(queues = RabbitMQConfig.QUEUE_NAME)
    public void receiveMessage(Map<String, String> message) {
        String operation = message.get("operation");

        switch (operation) {
            case "CREATE":
                System.out.println(">>> CREATE received — indexing to Elasticsearch");
                elasticsearchIndexService.indexPlan(message.get("body"));
                break;
            case "UPDATE":
                System.out.println(">>> UPDATE received — re-indexing to Elasticsearch");
                elasticsearchIndexService.indexPlan(message.get("body"));
                break;
            case "DELETE":
                System.out.println(">>> DELETE received — removing from Elasticsearch");
                elasticsearchIndexService.deletePlan(message.get("objectId"));
                break;
            default:
                System.out.println(">>> Unknown operation: " + operation);
        }
    }
}