
package com.example.project.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.entity.GotoDestination;
import com.example.project.service.GotoDestinationService;

@RestController
@RequestMapping("/api/captain/goto")
public class GotoDestinationController {

    private final GotoDestinationService destinationService;

    public GotoDestinationController(
            GotoDestinationService destinationService) {
        this.destinationService = destinationService;
    }

    public record DestinationRequest(
            String destinationName,
            String address,
            Double latitude,
            Double longitude) {
    }

    public record DestinationResponse(
            Long id,
            String destinationName,
            String address,
            Double latitude,
            Double longitude,
            boolean active) {
    }

    private DestinationResponse toResponse(GotoDestination destination) {
        return new DestinationResponse(
                destination.getId(),
                destination.getDestinationName(),
                destination.getAddress(),
                destination.getLatitude(),
                destination.getLongitude(),
                destination.isActive()
        );
    }

    // GET ALL DESTINATIONS
    @GetMapping("/destinations")
    public ResponseEntity<?> getDestinations(Principal principal) {
        try {
            List<DestinationResponse> response =
                    destinationService.getDestinations(principal.getName())
                    .stream()
                    .map(this::toResponse)
                    .toList();

            return ResponseEntity.ok(response);

        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(e.getMessage());
        }
    }

    // ADD NEW DESTINATION
    @PostMapping("/destinations")
    public ResponseEntity<?> addDestination(
            @RequestBody DestinationRequest request,
            Principal principal) {
        try {
            GotoDestination destination =
                    destinationService.addDestination(
                            principal.getName(),
                            request.destinationName(),
                            request.address(),
                            request.latitude(),
                            request.longitude()
                    );

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(toResponse(destination));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());

        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(e.getMessage());
        }
    }

    // UPDATE DESTINATION
    @PutMapping("/destinations/{id}")
    public ResponseEntity<?> updateDestination(
            @PathVariable Long id,
            @RequestBody DestinationRequest request,
            Principal principal) {
        try {
            GotoDestination destination =
                    destinationService.updateDestination(
                            principal.getName(),
                            id,
                            request.destinationName(),
                            request.address(),
                            request.latitude(),
                            request.longitude()
                    );

            return ResponseEntity.ok(toResponse(destination));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(e.getMessage());

        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(e.getMessage());
        }
    }

    // ACTIVATE ONE DESTINATION
    @PutMapping("/destinations/{id}/activate")
    public ResponseEntity<?> activateDestination(
            @PathVariable Long id,
            Principal principal) {
        try {
            GotoDestination destination =
                    destinationService.activateDestination(
                            principal.getName(), id);

            return ResponseEntity.ok(toResponse(destination));

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // DEACTIVATE ONE DESTINATION
    @PutMapping("/destinations/{id}/deactivate")
    public ResponseEntity<?> deactivateSingleDestination(
            @PathVariable Long id,
            Principal principal) {
        try {
            destinationService.deactivateDestination(
                    principal.getName(), id);

            return ResponseEntity.ok(
                    "Destination turned OFF successfully");

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // DEACTIVATE ALL DESTINATIONS
    @PutMapping("/destinations/deactivate")
    public ResponseEntity<?> deactivateAllDestinations(
            Principal principal) {
        try {
            destinationService.deactivateDestination(
                    principal.getName());

            return ResponseEntity.ok(
                    "All GOTO destinations turned OFF successfully");

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // DELETE DESTINATION
    @DeleteMapping("/destinations/{id}")
    public ResponseEntity<?> deleteDestination(
            @PathVariable Long id,
            Principal principal) {
        try {
            destinationService.deleteDestination(
                    principal.getName(), id);

            return ResponseEntity.ok(
                    "Destination deleted successfully");

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
