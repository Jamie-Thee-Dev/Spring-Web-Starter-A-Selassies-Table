package com.selassies.table.controller;

import com.selassies.table.dto.AvailabilityQuery;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.service.TableAvailabilityService;
import com.selassies.table.web.GlobalExceptionHandler.ApiError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping(value = "/api/availability", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Availability", description = "Which tables a party can book at a given time")
public class AvailabilityController {

    private final TableAvailabilityService availability;

    public AvailabilityController(TableAvailabilityService availability) {
        this.availability = availability;
    }

    @GetMapping
    @Operation(operationId = "findFreeTables",
            summary = "List tables that seat the party and are free for a two-hour sitting",
            description = "date is YYYY-MM-DD, time is HH:mm, partySize is 1 or more")
    @ApiResponse(responseCode = "200", description = "Free tables, possibly none")
    @ApiResponse(responseCode = "400", description = "A parameter is missing or invalid",
            content = @Content(schema = @Schema(implementation = ApiError.class)))
    public List<TableResponse> freeTables(@ParameterObject @Valid AvailabilityQuery query) {
        return availability.findFreeTables(query);
    }
}
