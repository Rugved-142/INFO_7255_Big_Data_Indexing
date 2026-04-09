package com.example.bigdata.service;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch.core.DeleteByQueryRequest;
import co.elastic.clients.elasticsearch.core.DeleteRequest;
import co.elastic.clients.elasticsearch.core.IndexRequest;
import co.elastic.clients.elasticsearch.indices.CreateIndexRequest;
import co.elastic.clients.elasticsearch.indices.ExistsRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.StringReader;
import java.util.HashMap;
import java.util.Map;

@Service
public class ElasticsearchIndexService {

    private static final String INDEX_NAME = "plans";

    @Autowired
    private ElasticsearchClient esClient;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @PostConstruct
    public void createIndexIfNotExists() {
        try {
            boolean exists = esClient.indices().exists(
                    ExistsRequest.of(e -> e.index(INDEX_NAME))
            ).value();

            if (!exists) {
                String mapping = """
                {
                    "mappings": {
                        "properties": {
                            "objectId": { "type": "keyword" },
                            "objectType": { "type": "keyword" },
                            "_org": { "type": "keyword" },
                            "planType": { "type": "keyword" },
                            "creationDate": { "type": "keyword" },
                            "name": { "type": "text" },
                            "deductible": { "type": "integer" },
                            "copay": { "type": "integer" },
                            "plan_join": {
                                "type": "join",
                                "relations": {
                                    "plan": ["membercostshare", "planservice"],
                                    "planservice": ["linkedservice", "planservicecostshare"]
                                }
                            }
                        }
                    }
                }
                """;

                esClient.indices().create(CreateIndexRequest.of(c -> c
                        .index(INDEX_NAME)
                        .withJson(new StringReader(mapping))
                ));

                System.out.println(">>> Elasticsearch index 'plans' created with parent-child mapping");
            }
        } catch (IOException e) {
            throw new RuntimeException("Failed to create Elasticsearch index", e);
        }
    }

    // ==================== INDEX (CREATE/UPDATE) ====================

    public void indexPlan(String planJson) {
        try {
            JsonNode root = objectMapper.readTree(planJson);
            String planId = root.get("objectId").asText();

            // 1. Index the plan (parent)
            Map<String, Object> planDoc = buildFlatMap(root);
            planDoc.put("plan_join", Map.of("name", "plan"));

            esClient.index(IndexRequest.of(i -> i
                    .index(INDEX_NAME)
                    .id(planId)
                    .routing(planId)
                    .document(planDoc)
            ));

            // 2. Index planCostShares (child of plan)
            if (root.has("planCostShares")) {
                JsonNode costShares = root.get("planCostShares");
                String costShareId = costShares.get("objectId").asText();

                Map<String, Object> costShareDoc = buildFlatMap(costShares);
                costShareDoc.put("plan_join", Map.of(
                        "name", "membercostshare",
                        "parent", planId
                ));

                esClient.index(IndexRequest.of(i -> i
                        .index(INDEX_NAME)
                        .id(costShareId)
                        .routing(planId)
                        .document(costShareDoc)
                ));
            }

            // 3. Index linkedPlanServices
            if (root.has("linkedPlanServices")) {
                for (JsonNode service : root.get("linkedPlanServices")) {
                    String serviceId = service.get("objectId").asText();

                    // Index the planservice (child of plan)
                    Map<String, Object> serviceDoc = buildFlatMap(service);
                    serviceDoc.put("plan_join", Map.of(
                            "name", "planservice",
                            "parent", planId
                    ));

                    esClient.index(IndexRequest.of(i -> i
                            .index(INDEX_NAME)
                            .id(serviceId)
                            .routing(planId)
                            .document(serviceDoc)
                    ));

                    // Index linkedService (child of planservice)
                    if (service.has("linkedService")) {
                        JsonNode linkedService = service.get("linkedService");
                        String linkedServiceId = linkedService.get("objectId").asText();

                        Map<String, Object> linkedServiceDoc = buildFlatMap(linkedService);
                        linkedServiceDoc.put("plan_join", Map.of(
                                "name", "linkedservice",
                                "parent", serviceId
                        ));

                        esClient.index(IndexRequest.of(i -> i
                                .index(INDEX_NAME)
                                .id(linkedServiceId)
                                .routing(planId)
                                .document(linkedServiceDoc)
                        ));
                    }

                    // Index planserviceCostShares (child of planservice)
                    if (service.has("planserviceCostShares")) {
                        JsonNode psCostShares = service.get("planserviceCostShares");
                        String psCostShareId = psCostShares.get("objectId").asText();

                        Map<String, Object> psCostShareDoc = buildFlatMap(psCostShares);
                        psCostShareDoc.put("plan_join", Map.of(
                                "name", "planservicecostshare",
                                "parent", serviceId
                        ));

                        esClient.index(IndexRequest.of(i -> i
                                .index(INDEX_NAME)
                                .id(psCostShareId)
                                .routing(planId)
                                .document(psCostShareDoc)
                        ));
                    }
                }
            }

            System.out.println(">>> Indexed plan and all children to Elasticsearch: " + planId);

        } catch (Exception e) {
            throw new RuntimeException("Failed to index plan to Elasticsearch", e);
        }
    }

    // ==================== DELETE ====================

    public void deletePlan(String objectId) {
        try {
            // Delete all documents with this routing (plan + all children)
            esClient.deleteByQuery(DeleteByQueryRequest.of(d -> d
                    .index(INDEX_NAME)
                    .routing(objectId)
                    .query(q -> q.matchAll(m -> m))
            ));

            System.out.println(">>> Deleted plan and all children from Elasticsearch: " + objectId);

        } catch (Exception e) {
            throw new RuntimeException("Failed to delete plan from Elasticsearch", e);
        }
    }

    // ==================== HELPER ====================

    private Map<String, Object> buildFlatMap(JsonNode node) {
        Map<String, Object> map = new HashMap<>();
        node.fieldNames().forEachRemaining(field -> {
            JsonNode value = node.get(field);
            // Skip nested objects and arrays — only flat fields
            if (!value.isObject() && !value.isArray()) {
                if (value.isInt()) map.put(field, value.intValue());
                else if (value.isLong()) map.put(field, value.longValue());
                else if (value.isDouble()) map.put(field, value.doubleValue());
                else if (value.isBoolean()) map.put(field, value.booleanValue());
                else map.put(field, value.asText());
            }
        });
        return map;
    }
}