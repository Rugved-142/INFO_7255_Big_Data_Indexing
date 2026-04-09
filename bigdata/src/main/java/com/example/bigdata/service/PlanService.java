package com.example.bigdata.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Service
public class PlanService {

    private static final String SEP = ":";
    private static final String CHILDREN_SUFFIX = ":children";

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    // ==================== DECOMPOSED SAVE ====================

    public void savePlan(String objectId, String planJson) {
        try {
            // Clean up old children sets before re-saving
            String redisKey = "plan" + SEP + objectId;
            if (redisTemplate.hasKey(redisKey)) {
                deleteChildrenSets(redisKey);
            }

            JsonNode rootNode = objectMapper.readTree(planJson);
            saveNodeRecursive(rootNode);
        } catch (Exception e) {
            throw new RuntimeException("Failed to save decomposed plan", e);
        }
    }

    private void saveNodeRecursive(JsonNode node) {
        String objectId = node.get("objectId").asText();
        String objectType = node.get("objectType").asText();
        String redisKey = objectType + SEP + objectId;

        // Separate simple fields from child objects/arrays
        ObjectNode flatNode = objectMapper.createObjectNode();

        node.fieldNames().forEachRemaining(fieldName -> {
            JsonNode fieldValue = node.get(fieldName);

            if (fieldValue.isObject() && fieldValue.has("objectId") && fieldValue.has("objectType")) {
                // Single child object
                String childType = fieldValue.get("objectType").asText();
                String childId = fieldValue.get("objectId").asText();
                String childKey = childType + SEP + childId;

                redisTemplate.opsForSet().add(redisKey + CHILDREN_SUFFIX,
                        fieldName + SEP + childKey + SEP + "false");

                saveNodeRecursive(fieldValue);

            } else if (fieldValue.isArray() && fieldValue.size() > 0 && fieldValue.get(0).has("objectId")) {
                // Array of child objects
                for (JsonNode arrayElement : fieldValue) {
                    String childType = arrayElement.get("objectType").asText();
                    String childId = arrayElement.get("objectId").asText();
                    String childKey = childType + SEP + childId;

                    redisTemplate.opsForSet().add(redisKey + CHILDREN_SUFFIX,
                            fieldName + SEP + childKey + SEP + "true");

                    saveNodeRecursive(arrayElement);
                }
            } else {
                flatNode.set(fieldName, fieldValue);
            }
        });

        try {
            redisTemplate.opsForValue().set(redisKey, objectMapper.writeValueAsString(flatNode));
        } catch (Exception e) {
            throw new RuntimeException("Failed to store node: " + redisKey, e);
        }
    }

    private void deleteChildrenSets(String redisKey) {
        Set<String> children = redisTemplate.opsForSet().members(redisKey + CHILDREN_SUFFIX);
        if (children != null) {
            for (String child : children) {
                String[] parts = child.split(SEP);
                String childKey = parts[1] + SEP + parts[2];
                deleteChildrenSets(childKey);
            }
        }
        redisTemplate.delete(redisKey + CHILDREN_SUFFIX);
    }

    // ==================== DECOMPOSED GET ====================

    public String getPlan(String objectId) {
        try {
            String redisKey = "plan" + SEP + objectId;
            JsonNode fullNode = getNodeRecursive(redisKey);
            return objectMapper.writeValueAsString(fullNode);
        } catch (Exception e) {
            throw new RuntimeException("Failed to get decomposed plan", e);
        }
    }

    private JsonNode getNodeRecursive(String redisKey) {
        try {
            String flatJson = redisTemplate.opsForValue().get(redisKey);
            if (flatJson == null) return null;

            ObjectNode node = (ObjectNode) objectMapper.readTree(flatJson);

            Set<String> children = redisTemplate.opsForSet().members(redisKey + CHILDREN_SUFFIX);
            if (children == null || children.isEmpty()) return node;

            Map<String, List<String>> arrayFields = new LinkedHashMap<>();
            Map<String, String> objectFields = new LinkedHashMap<>();

            for (String child : children) {
                String[] parts = child.split(SEP);
                String fieldName = parts[0];
                String childKey = parts[1] + SEP + parts[2];
                boolean isArray = Boolean.parseBoolean(parts[3]);

                if (isArray) {
                    arrayFields.computeIfAbsent(fieldName, k -> new ArrayList<>()).add(childKey);
                } else {
                    objectFields.put(fieldName, childKey);
                }
            }

            for (Map.Entry<String, String> entry : objectFields.entrySet()) {
                JsonNode childNode = getNodeRecursive(entry.getValue());
                if (childNode != null) {
                    node.set(entry.getKey(), childNode);
                }
            }

            for (Map.Entry<String, List<String>> entry : arrayFields.entrySet()) {
                ArrayNode arrayNode = objectMapper.createArrayNode();
                for (String childKey : entry.getValue()) {
                    JsonNode childNode = getNodeRecursive(childKey);
                    if (childNode != null) {
                        arrayNode.add(childNode);
                    }
                }
                node.set(entry.getKey(), arrayNode);
            }

            return node;
        } catch (Exception e) {
            throw new RuntimeException("Failed to reconstruct node: " + redisKey, e);
        }
    }

    // ==================== CASCADED DELETE ====================

    public boolean deletePlan(String objectId) {
        String redisKey = "plan" + SEP + objectId;
        return deleteNodeCascaded(redisKey);
    }

    private boolean deleteNodeCascaded(String redisKey) {
        Set<String> children = redisTemplate.opsForSet().members(redisKey + CHILDREN_SUFFIX);
        if (children != null) {
            for (String child : children) {
                String[] parts = child.split(SEP);
                String childKey = parts[1] + SEP + parts[2];
                deleteNodeCascaded(childKey);
            }
        }

        redisTemplate.delete(redisKey + CHILDREN_SUFFIX);
        return redisTemplate.delete(redisKey);
    }

    // ==================== PLAN EXISTS ====================

    public boolean planExist(String objectId) {
        String redisKey = "plan" + SEP + objectId;
        return redisTemplate.hasKey(redisKey);
    }

    // ==================== EXTRACT OBJECT ID ====================

    public String extractObjectId(String jsonString) {
        try {
            JsonNode jsonNode = objectMapper.readTree(jsonString);
            JsonNode objectId = jsonNode.get("objectId");
            if (objectId == null) {
                throw new RuntimeException("ObjectId not found");
            }
            return objectId.asText();
        } catch (Exception e) {
            throw new RuntimeException("Failed to extract objectId", e);
        }
    }

    // ==================== ETAG ====================

    public String generateEtag(String jsonString) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hashBytes = md.digest(jsonString.getBytes(StandardCharsets.UTF_8));

            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return "\"" + sb + "\"";
        } catch (Exception e) {
            throw new RuntimeException("Failed to generate etag", e);
        }
    }

    // ==================== MERGE ====================

    public String mergePlan(String existingJson, String patchJson) {
        try {
            JsonNode existingNode = objectMapper.readTree(existingJson);
            JsonNode patchNode = objectMapper.readTree(patchJson);

            JsonNode mergedNode = mergeNodes(existingNode, patchNode);
            return objectMapper.writeValueAsString(mergedNode);
        } catch (Exception e) {
            throw new RuntimeException("Failed to merge plan", e);
        }
    }

    private JsonNode mergeNodes(JsonNode existingNode, JsonNode patchNode) {
        ObjectNode merged = existingNode.deepCopy();

        patchNode.fieldNames().forEachRemaining(fieldName -> {
            JsonNode patchValue = patchNode.get(fieldName);

            if (patchValue.isNull()) {
                merged.remove(fieldName);
            } else if (patchValue.isObject() && merged.has(fieldName) && merged.get(fieldName).isObject()) {
                JsonNode mergedChild = mergeNodes(merged.get(fieldName), patchValue);
                merged.set(fieldName, mergedChild);
            } else {
                merged.set(fieldName, patchValue);
            }
        });

        return merged;
    }
}