package com.example.bigdata.controller;

import com.example.bigdata.service.JsonSchemaValidator;
import com.example.bigdata.service.MessagePublisher;
import com.example.bigdata.service.PlanService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.networknt.schema.ValidationMessage;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/plan")
public class PlanController {

    @Autowired
    private PlanService planService;
    @Autowired
    private JsonSchemaValidator jsonSchemaValidator;
    @Autowired
    private MessagePublisher messagePublisher;

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> createPlan(@RequestBody String planJson) throws JsonProcessingException {

        Set<ValidationMessage> errors = jsonSchemaValidator.validate(planJson);
        if (!errors.isEmpty()) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Schema validation failed", "details", jsonSchemaValidator.getValidationErrors(planJson)));
        }

        String objectId = planService.extractObjectId(planJson);

        if (planService.planExist(objectId)) {
            return ResponseEntity
                    .status(HttpStatus.CONFLICT)
                    .body(Map.of("error", "Plan already exists with id: " + objectId));
        }

        planService.savePlan(objectId, planJson);
        messagePublisher.publishCreate(planJson);

        String savedPlan = planService.getPlan(objectId);
        String eTag = planService.generateEtag(savedPlan);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .eTag(eTag)
                .body(Map.of("message", "Plan created successfully", "objectId", objectId));
    }

    @GetMapping("/{objectId}")
    public ResponseEntity<Object> getPlan(@PathVariable String objectId, @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch) {

        if (!planService.planExist(objectId)) {
            return ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Plan does not exist with id: " + objectId));
        }

        String planJson = planService.getPlan(objectId);
        String currentETag = planService.generateEtag(planJson);

        if (ifNoneMatch != null && ifNoneMatch.equals(currentETag)) {
            return ResponseEntity
                    .status(HttpStatus.NOT_MODIFIED)
                    .build();
        }

        return ResponseEntity
                .status(HttpStatus.OK)
                .eTag(currentETag)
                .body(planJson);
    }

    @DeleteMapping("/{objectId}")
    public ResponseEntity<Object> deletePlan(@PathVariable String objectId) {

        if (!planService.planExist(objectId)) {
            return ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Plan not found with id: " + objectId));
        }

        messagePublisher.publishDelete(objectId);
        planService.deletePlan(objectId);

        return ResponseEntity.noContent().build();
    }

    @PutMapping(value = "/{objectId}", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> updatePlan(
            @PathVariable String objectId,
            @RequestBody String planJson,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = true) String ifMatch) {

        if (!planService.planExist(objectId)) {
            return ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Plan not found with id: " + objectId));
        }

        String currentPlanJson = planService.getPlan(objectId);
        String currentETag = planService.generateEtag(currentPlanJson);
        if (!currentETag.equals(ifMatch)) {
            return ResponseEntity
                    .status(HttpStatus.PRECONDITION_FAILED)
                    .body(Map.of("error", "ETag mismatch. Plan has been modified since last read."));
        }

        Set<ValidationMessage> errors = jsonSchemaValidator.validate(planJson);
        if (!errors.isEmpty()) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Schema validation failed", "details", jsonSchemaValidator.getValidationErrors(planJson)));
        }

        String bodyObjectId = planService.extractObjectId(planJson);
        if (!objectId.equals(bodyObjectId)) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "ObjectId in path does not match objectId in body"));
        }

        planService.savePlan(objectId, planJson);
        messagePublisher.publishUpdate(planJson);

        String savedPlan = planService.getPlan(objectId);
        String newETag = planService.generateEtag(savedPlan);

        return ResponseEntity
                .status(HttpStatus.OK)
                .eTag(newETag)
                .body(Map.of("message", "Plan updated successfully", "objectId", objectId));
    }

    @PatchMapping(value = "/{objectId}", consumes = "application/merge-patch+json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Object> patchPlan(
            @PathVariable String objectId,
            @RequestBody String patchJson,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = true) String ifMatch) {

        if (!planService.planExist(objectId)) {
            return ResponseEntity
                    .status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Plan not found with id: " + objectId));
        }

        String currentPlanJson = planService.getPlan(objectId);
        String currentETag = planService.generateEtag(currentPlanJson);

        if (!currentETag.equals(ifMatch)) {
            return ResponseEntity
                    .status(HttpStatus.PRECONDITION_FAILED)
                    .body(Map.of("error", "ETag mismatch. Plan has been modified since last read."));
        }

        String mergedJson = planService.mergePlan(currentPlanJson, patchJson);

        Set<ValidationMessage> errors = jsonSchemaValidator.validate(mergedJson);
        if (!errors.isEmpty()) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", "Schema validation failed after merge", "details", jsonSchemaValidator.getValidationErrors(mergedJson)));
        }

        planService.savePlan(objectId, mergedJson);
        messagePublisher.publishUpdate(mergedJson);

        String savedPlan = planService.getPlan(objectId);
        String newETag = planService.generateEtag(savedPlan);

        return ResponseEntity
                .status(HttpStatus.OK)
                .eTag(newETag)
                .body(Map.of("message", "Plan patched successfully", "objectId", objectId));
    }
}