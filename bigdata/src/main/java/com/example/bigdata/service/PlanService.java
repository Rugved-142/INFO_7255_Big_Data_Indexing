package com.example.bigdata.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Service
public class PlanService {

    private static final String PLAN_KEY_PREFIX = "plan:";

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public void savePlan(String objectId, String planJson){
        String key = PLAN_KEY_PREFIX + objectId;
        redisTemplate.opsForValue().set(key, planJson);
    }
    public String getPlan(String objectId){
        String key = PLAN_KEY_PREFIX + objectId;
        return redisTemplate.opsForValue().get(key);
    }

    public boolean deletePlan(String objectId){
        String key = PLAN_KEY_PREFIX + objectId;
        return redisTemplate.delete(key);
    }

    public boolean planExist(String objectId){
        String key = PLAN_KEY_PREFIX + objectId;
        return redisTemplate.hasKey(key);
    }

    public String extractObjectId(String jsonString) {
        try {
            JsonNode jsonNode = objectMapper.readTree(jsonString);
            JsonNode objectId = jsonNode.get("objectId");
            if(objectId == null){
                throw new RuntimeException("ObjectId not found");
            }
            return objectId.asText();

        } catch (Exception e) {
            throw new RuntimeException("Failed to extract objectId",e);
        }
    }

    public String generateEtag(String jsonString) {
        try{
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hashBytes = md.digest(jsonString.getBytes(StandardCharsets.UTF_8));

            StringBuilder sb = new StringBuilder();
            for (byte b : hashBytes) {
                sb.append(String.format("%02x", b));
            }
            return "\""+ sb +"\"";
        }catch(Exception e){
            throw new RuntimeException("Failed to generate etag",e);
        }
    }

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
                // RFC 7386: null means remove the field
                merged.remove(fieldName);
            } else if (patchValue.isObject() && merged.has(fieldName) && merged.get(fieldName).isObject()) {
                // Recursively merge nested objects
                JsonNode mergedChild = mergeNodes(merged.get(fieldName), patchValue);
                merged.set(fieldName, mergedChild);
            } else {
                // Overwrite with new value
                merged.set(fieldName, patchValue);
            }
        });

        return merged;
    }
}
