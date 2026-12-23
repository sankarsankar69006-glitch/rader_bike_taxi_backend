
package com.example.project.controller;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.entity.RideRequest;
import com.example.project.entity.User;
import com.example.project.service.RideRequestService;
import com.example.project.service.NearbyCaptainService;
import com.example.project.service.RideDispatchService;

@RestController
@RequestMapping("/api/customer/rides")
@CrossOrigin(
    origins = "http://localhost:5173",
    allowCredentials = "true"
)
public class RideRequestController {

    private static final Logger log =
            LoggerFactory.getLogger(RideRequestController.class);

    private final RideRequestService rideRequestService;
    private final NearbyCaptainService nearbyCaptainService;
    private final RideDispatchService rideDispatchService;

    public RideRequestController(
            RideRequestService rideRequestService,
            NearbyCaptainService nearbyCaptainService,
            RideDispatchService rideDispatchService) {

        this.rideRequestService = rideRequestService;
        this.nearbyCaptainService = nearbyCaptainService;
        this.rideDispatchService = rideDispatchService;
    }

    // CREATE RIDE REQUEST
    @PostMapping("/request")
    public ResponseEntity<?> createRideRequest(
            @RequestBody RideRequestRequest request) {

        try {
            RideRequest ride = rideRequestService.createRideRequest(
                    request.getCustomerId(),
                    request.getPickupAddress(),
                    request.getPickupLatitude(),
                    request.getPickupLongitude(),
                    request.getDestinationAddress(),
                    request.getDestinationLatitude(),
                    request.getDestinationLongitude()
            );

            RideResponse rideResponse = new RideResponse(ride);

            try {
                rideDispatchService.dispatchNextCaptain(ride.getId());

                log.info(
                        "Sequential captain dispatch started for ride #{}",
                        ride.getId()
                );

            } catch (Exception notificationError) {
                log.error(
                        "Ride #{} saved, but sequential dispatch failed",
                        ride.getId(),
                        notificationError
                );
            }

            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(rideResponse);

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, e.getMessage()));
        }
    }

    // FIND NEARBY CAPTAINS
    @GetMapping("/nearby-captains")
    public ResponseEntity<?> findNearbyCaptains(
            @RequestParam double pickupLatitude,
            @RequestParam double pickupLongitude) {

        try {
            List<NearbyCaptainService.NearbyCaptainResponse> captains =
                    nearbyCaptainService.findNearbyCaptains(
                            pickupLatitude,
                            pickupLongitude
                    );

            return ResponseEntity.ok(captains);

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, e.getMessage()));
        }
    }

    // GET CUSTOMER RIDE HISTORY
    @GetMapping("/customer/{customerId}")
    public ResponseEntity<?> getCustomerRides(
            @PathVariable Long customerId) {

        try {
            List<RideResponse> rides = rideRequestService
                    .getCustomerRides(customerId)
                    .stream()
                    .map(RideResponse::new)
                    .toList();

            return ResponseEntity.ok(rides);

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, e.getMessage()));
        }
    }

    // CUSTOMER ONLY: GET RIDE OTP
    @GetMapping("/customer/{customerId}/{rideId}/otp")
    public ResponseEntity<?> getCustomerRideOtp(
            @PathVariable Long customerId,
            @PathVariable Long rideId) {

        try {
            String otp = rideRequestService.getCustomerRideOtp(
                    customerId,
                    rideId
            );

            return ResponseEntity.ok(
                    new OtpResponse(
                            true,
                            "Ride OTP retrieved successfully",
                            otp
                    )
            );

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, e.getMessage()));
        }
    }

    // CUSTOMER RATE CAPTAIN
    @PutMapping("/customer/{customerId}/{rideId}/rating")
    public ResponseEntity<?> rateCaptain(
            @PathVariable Long customerId,
            @PathVariable Long rideId,
            @RequestBody Map<String, Integer> request) {

        try {
            Integer rating = request.get("rating");

            RideRequest ride = rideRequestService.rateCaptain(
                    customerId,
                    rideId,
                    rating
            );

            return ResponseEntity.ok(
                    new RatingResponse(
                            true,
                            "Captain rating submitted successfully",
                            ride.getCaptainRating()
                    )
            );

        } catch (RuntimeException e) {
            return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, e.getMessage()));
        }
    }

    // CUSTOMER CANCEL RIDE
    @PutMapping("/customer/{customerId}/{rideId}/cancel")
    public ResponseEntity<?> cancelCustomerRide(
            @PathVariable Long customerId,
            @PathVariable Long rideId) {

        try {
            RideRequest ride = rideRequestService.cancelCustomerRide(
                    customerId,
                    rideId
            );

            boolean permanentlyCancelled =
                    "CANCELLED".equalsIgnoreCase(ride.getStatus());

            String message = permanentlyCancelled
                    ? "Your booking has been cancelled after 3 customer cancellations. Please create a new booking."
                    : "Ride cancelled successfully. Searching for another nearby captain.";

            return ResponseEntity.ok(
                    new CancellationResponse(
                            true,
                            message,
                            ride.getStatus(),
                            ride.getCustomerCancellationCount(),
                            ride.getCaptainCancellationCount()
                    )
            );

        } catch (RuntimeException e) {
            log.error(
                    "Customer cancellation failed for ride #{}",
                    rideId,
                    e
            );

            return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, e.getMessage()));
        }
    }

    // REQUEST DTO
    public static class RideRequestRequest {

        private Long customerId;
        private String pickupAddress;
        private Double pickupLatitude;
        private Double pickupLongitude;
        private String destinationAddress;
        private Double destinationLatitude;
        private Double destinationLongitude;

        public Long getCustomerId() { return customerId; }
        public void setCustomerId(Long customerId) { this.customerId = customerId; }

        public String getPickupAddress() { return pickupAddress; }
        public void setPickupAddress(String pickupAddress) { this.pickupAddress = pickupAddress; }

        public Double getPickupLatitude() { return pickupLatitude; }
        public void setPickupLatitude(Double pickupLatitude) { this.pickupLatitude = pickupLatitude; }

        public Double getPickupLongitude() { return pickupLongitude; }
        public void setPickupLongitude(Double pickupLongitude) { this.pickupLongitude = pickupLongitude; }

        public String getDestinationAddress() { return destinationAddress; }
        public void setDestinationAddress(String destinationAddress) { this.destinationAddress = destinationAddress; }

        public Double getDestinationLatitude() { return destinationLatitude; }
        public void setDestinationLatitude(Double destinationLatitude) { this.destinationLatitude = destinationLatitude; }

        public Double getDestinationLongitude() { return destinationLongitude; }
        public void setDestinationLongitude(Double destinationLongitude) { this.destinationLongitude = destinationLongitude; }
    }

    // SAFE RIDE RESPONSE DTO
    public static class RideResponse {

        private Long rideId;
        private Long customerId;
        private String customerName;
        private String pickupAddress;
        private Double pickupLatitude;
        private Double pickupLongitude;
        private String destinationAddress;
        private Double destinationLatitude;
        private Double destinationLongitude;
        private String status;
        private LocalDateTime createdAt;
        private Long assignedCaptainId;
        private String assignedCaptainName;
        private String assignedCaptainMobileNumber;
        private Number estimatedDistanceKm;
        private Number estimatedFare;
        private Number actualDistanceKm;
        private Number finalFare;
        private String paymentStatus;
        private Integer captainRating;

        public RideResponse(RideRequest ride) {

            this.rideId = ride.getId();
            this.customerId = ride.getCustomer().getId();
            this.customerName = ride.getCustomer().getFullName();
            this.pickupAddress = ride.getPickupAddress();
            this.pickupLatitude = ride.getPickupLatitude();
            this.pickupLongitude = ride.getPickupLongitude();
            this.destinationAddress = ride.getDestinationAddress();
            this.destinationLatitude = ride.getDestinationLatitude();
            this.destinationLongitude = ride.getDestinationLongitude();
            this.status = ride.getStatus();
            this.createdAt = ride.getCreatedAt();

            User captain = ride.getAssignedCaptain();

            if (captain != null) {
                this.assignedCaptainId = captain.getId();
                this.assignedCaptainName = captain.getFullName();

                if ("ACCEPTED".equalsIgnoreCase(ride.getStatus())
                        || "ARRIVED".equalsIgnoreCase(ride.getStatus())
                        || "RIDE_STARTED".equalsIgnoreCase(ride.getStatus())) {

                    this.assignedCaptainMobileNumber =
                            captain.getMobileNumber();
                }
            }

            this.estimatedDistanceKm = ride.getEstimatedDistanceKm();
            this.estimatedFare = ride.getEstimatedFare();
            this.actualDistanceKm = ride.getActualDistanceKm();
            this.finalFare = ride.getFinalFare();
            this.paymentStatus = ride.getPaymentStatus();
            this.captainRating = ride.getCaptainRating();
        }

        public Long getRideId() { return rideId; }
        public Long getCustomerId() { return customerId; }
        public String getCustomerName() { return customerName; }
        public String getPickupAddress() { return pickupAddress; }
        public Double getPickupLatitude() { return pickupLatitude; }
        public Double getPickupLongitude() { return pickupLongitude; }
        public String getDestinationAddress() { return destinationAddress; }
        public Double getDestinationLatitude() { return destinationLatitude; }
        public Double getDestinationLongitude() { return destinationLongitude; }
        public String getStatus() { return status; }
        public LocalDateTime getCreatedAt() { return createdAt; }
        public Long getAssignedCaptainId() { return assignedCaptainId; }
        public String getAssignedCaptainName() { return assignedCaptainName; }
        public String getAssignedCaptainMobileNumber() { return assignedCaptainMobileNumber; }
        public Number getEstimatedDistanceKm() { return estimatedDistanceKm; }
        public Number getEstimatedFare() { return estimatedFare; }
        public Number getActualDistanceKm() { return actualDistanceKm; }
        public Number getFinalFare() { return finalFare; }
        public String getPaymentStatus() { return paymentStatus; }
        public Integer getCaptainRating() { return captainRating; }
    }

    // CUSTOMER OTP RESPONSE
    public static class OtpResponse {

        private boolean success;
        private String message;
        private String otp;

        public OtpResponse(boolean success, String message, String otp) {
            this.success = success;
            this.message = message;
            this.otp = otp;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public String getOtp() { return otp; }
    }

    // RATING RESPONSE
    public static class RatingResponse {

        private boolean success;
        private String message;
        private Integer rating;

        public RatingResponse(boolean success, String message, Integer rating) {
            this.success = success;
            this.message = message;
            this.rating = rating;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public Integer getRating() { return rating; }
    }

    // CANCELLATION RESPONSE
    public static class CancellationResponse {

        private boolean success;
        private String message;
        private String status;
        private Integer customerCancellationCount;
        private Integer captainCancellationCount;

        public CancellationResponse(
                boolean success,
                String message,
                String status,
                Integer customerCancellationCount,
                Integer captainCancellationCount) {

            this.success = success;
            this.message = message;
            this.status = status;
            this.customerCancellationCount = customerCancellationCount;
            this.captainCancellationCount = captainCancellationCount;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public String getStatus() { return status; }
        public Integer getCustomerCancellationCount() { return customerCancellationCount; }
        public Integer getCaptainCancellationCount() { return captainCancellationCount; }
    }

    // ERROR RESPONSE
    public static class ApiResponse {

        private boolean success;
        private String message;

        public ApiResponse(boolean success, String message) {
            this.success = success;
            this.message = message;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
    }
}
