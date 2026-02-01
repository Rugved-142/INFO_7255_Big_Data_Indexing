package com.example.bigdata.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import com.networknt.schema.ValidationMessage;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class JsonSchemaValidator {

    private JsonSchema jsonSchema;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @PostConstruct
    public void init() {
        try{
            InputStream schemaStream = getClass().getResourceAsStream("/schema/plan-schema.json");

            JsonSchemaFactory factory = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V7);
            this.jsonSchema = factory.getSchema(schemaStream);
        }catch(Exception e){
            throw new RuntimeException("Failed to load json schema", e);
        }
    }
    public boolean isValid(String json) {
        return validate(json).isEmpty();
    }
    public Set<ValidationMessage> validate(String jsonString){
        try{
            JsonNode jsonNode = objectMapper.readTree(jsonString);
            return jsonSchema.validate(jsonNode);

        }catch(Exception e){
            throw new RuntimeException("Failed to Validate json", e);
        }
    }
    public String getValidationErrors(String jsonString) {
        Set<ValidationMessage> errors = validate(jsonString);
        return errors.stream()
                .map(ValidationMessage::getMessage)
                .collect(Collectors.joining(", "));
    }
}
