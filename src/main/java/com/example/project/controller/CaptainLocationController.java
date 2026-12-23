
package com.example.project.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import com.example.project.entity.CaptainLocation;
import com.example.project.entity.RideLocation;
import com.example.project.entity.RideRequest;
import com.example.project.entity.User;
import com.example.project.repository.CaptainLocationRepository;
import com.example.project.repository.RideLocationRepository;
import com.example.project.repository.RideRequestRepository;
import com.example.project.repository.UserRepository;

@RestController
@RequestMapping("/api/captain")
public class CaptainLocationController {

    private static final double MAX_LIVE_ACCURACY = 150.0;
    private static final double MAX_RIDE_ACCURACY = 50.0;

    private final UserRepository users;
    private final CaptainLocationRepository locations;
    private final RideRequestRepository rides;
    private final RideLocationRepository rideLocations;

    public CaptainLocationController(
            UserRepository users,
            CaptainLocationRepository locations,
            RideRequestRepository rides,
            RideLocationRepository rideLocations) {

        this.users = users;
        this.locations = locations;
        this.rides = rides;
        this.rideLocations = rideLocations;
    }

    // ==========================================
    // FIND LOGGED-IN CAPTAIN USING EMAIL OR MOBILE
    // ==========================================

    private User loggedInCaptain(UserDetails principal) {

        if (principal == null) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Please login first");
        }

        String username = principal.getUsername().trim();

        User user = users.findByEmailIgnoreCase(username)
                .or(() -> users.findByMobileNumber(username))
                .orElseThrow(() ->
                        new org.springframework.web.server.ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Captain account not found"));

        if (!"CAPTAIN".equalsIgnoreCase(user.getRole())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Captain account required");
        }

        return user;
    }

    // ==========================================
    // APPROVED CAPTAIN CHECK
    // ==========================================

    private User captain(UserDetails principal) {

        User user = loggedInCaptain(principal);

        if (!"APPROVED".equalsIgnoreCase(user.getVerificationStatus())) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only approved captains can use this feature");
        }

        return user;
    }

    // ==========================================
    // CAPTAIN VERIFICATION
    // ==========================================

    @GetMapping("/verification")
    public ResponseEntity<?> verification(
            @AuthenticationPrincipal UserDetails principal) {

        User user = loggedInCaptain(principal);

        return ResponseEntity.ok(Map.of(
                "status", user.getVerificationStatus(),
                "fullName", user.getFullName(),
                "rejectionReason",
                user.getRejectionReason() == null
                        ? "" : user.getRejectionReason()
        ));
    }

    // ==========================================
    // ON DUTY / OFF DUTY
    // ==========================================

    @PutMapping("/duty")
    public ResponseEntity<?> duty(
            @AuthenticationPrincipal UserDetails principal,
            @RequestBody Map<String, Boolean> body) {

        User user = captain(principal);

        if (body == null || body.get("onDuty") == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Duty status is required"));
        }

        boolean onDuty = body.get("onDuty");

        CaptainLocation location = locations.findByUserId(user.getId())
                .orElseGet(CaptainLocation::new);

        location.setUserId(user.getId());
        location.setOnDuty(onDuty);

        CaptainLocation savedLocation = locations.save(location);

        return ResponseEntity.ok(Map.of(
                "onDuty", savedLocation.isOnDuty(),
                "captainId", user.getId(),
                "message", onDuty
                        ? "You are now on duty"
                        : "You are now off duty"
        ));
    }

    // ==========================================
    // LIVE GPS LOCATION
    // ==========================================

    @PostMapping("/location")
    public ResponseEntity<?> location(
            @AuthenticationPrincipal UserDetails principal,
            @RequestBody Map<String, Number> body) {

        User user = captain(principal);

        if (body == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Coordinates are required"));
        }

        Number lat = body.get("latitude");
        Number lng = body.get("longitude");
        Number acc = body.get("accuracy");

        if (lat == null || lng == null || acc == null) {
            return ResponseEntity.badRequest()
                    .body(Map.of(
                            "error",
                            "Latitude, longitude and GPS accuracy are required"));
        }

        double latitude = lat.doubleValue();
        double longitude = lng.doubleValue();
        double accuracy = acc.doubleValue();

        if (!Double.isFinite(latitude)
                || !Double.isFinite(longitude)
                || !Double.isFinite(accuracy)
                || latitude < -90 || latitude > 90
                || longitude < -180 || longitude > 180
                || accuracy < 0) {

            return ResponseEntity.badRequest()
                    .body(Map.of("error", "Invalid GPS coordinates or accuracy"));
        }

        CaptainLocation location = locations.findByUserId(user.getId())
                .orElseThrow(() ->
                        new org.springframework.web.server.ResponseStatusException(
                                HttpStatus.FORBIDDEN,
                                "Please turn ON duty first"));

        if (!location.isOnDuty()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "You are OFF DUTY"));
        }

        if (accuracy > MAX_LIVE_ACCURACY) {
            return ResponseEntity.ok(Map.of(
                    "message", "GPS accuracy is too low. Waiting for better signal.",
                    "accuracy", accuracy,
                    "saved", false,
                    "ridePointSaved", false
            ));
        }

        // Save captain's live location
        location.setLatitude(latitude);
        location.setLongitude(longitude);
        location.setAccuracy(accuracy);
        location.setUpdatedAt(LocalDateTime.now());

        locations.save(location);

        boolean ridePointSaved = false;

        // Save ride GPS history only when accuracy is within 50 metres
        if (accuracy <= MAX_RIDE_ACCURACY) {

            List<RideRequest> activeRides =
                    rides.findByStatusOrderByCreatedAtDesc("RIDE_STARTED");

            for (RideRequest ride : activeRides) {

                if (ride.getAssignedCaptain() != null
                        && ride.getAssignedCaptain().getId().equals(user.getId())) {

                    RideLocation point = new RideLocation();

                    point.setRide(ride);
                    point.setLatitude(latitude);
                    point.setLongitude(longitude);
                    point.setRecordedAt(LocalDateTime.now());

                    rideLocations.save(point);

                    ridePointSaved = true;
                    break;
                }
            }
        }

        return ResponseEntity.ok(Map.of(
                "message", "Location updated successfully",
                "accuracy", accuracy,
                "saved", true,
                "ridePointSaved", ridePointSaved
        ));
    }
}
