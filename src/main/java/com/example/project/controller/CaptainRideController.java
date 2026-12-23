
package com.example.project.controller;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import com.example.project.entity.RideRequest;
import com.example.project.service.RideRequestService;

@RestController
@RequestMapping("/api/captain/rides")
public class CaptainRideController {

    private static final Logger log =
            LoggerFactory.getLogger(CaptainRideController.class);

    private final RideRequestService rideRequestService;

    public CaptainRideController(
            RideRequestService rideRequestService) {
        this.rideRequestService = rideRequestService;
    }

    // ACCEPT RIDE
    @PutMapping("/{rideId}/accept")
    public ResponseEntity<?> acceptRide(
            @PathVariable Long rideId,
            Principal principal) {

        try {
            requireLogin(principal);

            RideRequest ride = rideRequestService.acceptRide(
                    rideId,
                    principal.getName());

            return ResponseEntity.ok(
                    new ApiResponse(
                            true,
                            "Ride accepted successfully. Ride ID: "
                                    + ride.getId(),
                            ride.getCustomer().getMobileNumber()
                    )
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    // DECLINE RIDE
    @PutMapping("/{rideId}/decline")
    public ResponseEntity<?> declineRide(
            @PathVariable Long rideId,
            Principal principal) {

        try {
            requireLogin(principal);

            rideRequestService.declineRide(
                    rideId,
                    principal.getName());

            return ResponseEntity.ok(
                    new ApiResponse(
                            true,
                            "Ride declined successfully. Searching for the next captain."
                    )
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    // CAPTAIN CANCEL ACCEPTED RIDE
    @PutMapping("/{rideId}/cancel")
    public ResponseEntity<?> cancelRide(
            @PathVariable Long rideId,
            Principal principal) {

        try {
            requireLogin(principal);

            RideRequest ride =
                    rideRequestService.cancelCaptainRide(
                            rideId,
                            principal.getName());

            boolean permanentlyCancelled =
                    "CANCELLED".equalsIgnoreCase(
                            ride.getStatus());

            String message = permanentlyCancelled
                    ? "Booking cancelled after 3 unique captain attempts. Customer can create a new booking."
                    : "Ride cancelled successfully. Searching for the next captain.";

            return ResponseEntity.ok(
                    new CancellationResponse(
                            true,
                            message,
                            ride.getStatus(),
                            ride.getCaptainCancellationCount(),
                            ride.getCustomerCancellationCount()
                    )
            );

        } catch (RuntimeException e) {
            log.error(
                    "Captain cancellation failed for ride #{}",
                    rideId,
                    e);

            return error(e);
        }
    }

    // CAPTAIN ARRIVED
    @PutMapping("/{rideId}/arrived")
    public ResponseEntity<?> arrived(
            @PathVariable Long rideId,
            Principal principal) {

        try {
            requireLogin(principal);

            rideRequestService.markCaptainArrived(
                    rideId,
                    principal.getName());

            return ResponseEntity.ok(
                    new ApiResponse(
                            true,
                            "Captain arrived successfully. Customer OTP is ready."
                    )
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    // VERIFY CUSTOMER OTP
    @PostMapping("/{rideId}/verify-otp")
    public ResponseEntity<?> verifyOtp(
            @PathVariable Long rideId,
            @RequestBody Map<String, String> request,
            Principal principal) {

        try {
            requireLogin(principal);

            rideRequestService.verifyRideOtp(
                    rideId,
                    principal.getName(),
                    request.get("otp"));

            return ResponseEntity.ok(
                    new ApiResponse(
                            true,
                            "Customer OTP verified successfully. You can start the ride."
                    )
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    // START RIDE
    @PutMapping("/{rideId}/start")
    public ResponseEntity<?> startRide(
            @PathVariable Long rideId,
            Principal principal) {

        try {
            requireLogin(principal);

            RideRequest ride = rideRequestService.startRide(
                    rideId,
                    principal.getName());

            return ResponseEntity.ok(
                    new ApiResponse(
                            true,
                            "Ride started successfully. Ride ID: "
                                    + ride.getId()
                    )
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    // COMPLETE RIDE
    @PutMapping("/{rideId}/complete")
    public ResponseEntity<?> completeRide(
            @PathVariable Long rideId,
            Principal principal) {

        try {
            requireLogin(principal);

            RideRequest ride = rideRequestService.completeRide(
                    rideId,
                    principal.getName());

            return ResponseEntity.ok(
                    new RideCompletionResponse(
                            true,
                            "Ride completed successfully",
                            ride.getId(),
                            ride.getFinalFare(),
                            ride.getPaymentStatus()
                    )
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    // COLLECT FARE
    @PutMapping("/{rideId}/collect-fare")
    public ResponseEntity<?> collectFare(
            @PathVariable Long rideId,
            Principal principal) {

        try {
            requireLogin(principal);

            RideRequest ride = rideRequestService.collectFare(
                    rideId,
                    principal.getName());

            return ResponseEntity.ok(
                    new PaymentResponse(
                            true,
                            "Fare collected successfully",
                            ride.getId(),
                            ride.getFinalFare(),
                            ride.getPaymentStatus()
                    )
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    // CAPTAIN RATES CUSTOMER
    @PutMapping("/{rideId}/rating")
    public ResponseEntity<?> submitRating(
            @PathVariable Long rideId,
            @RequestBody Map<String, Integer> request,
            Principal principal) {

        try {
            requireLogin(principal);

            Integer rating = request.get("rating");

            rideRequestService.rateCustomer(
                    rideId,
                    principal.getName(),
                    rating);

            return ResponseEntity.ok(
                    new ApiResponse(
                            true,
                            "Rating submitted successfully"
                    )
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    // CAPTAIN EARNINGS
    @GetMapping("/earnings")
    public ResponseEntity<?> getEarnings(
            Principal principal) {

        try {
            requireLogin(principal);

            BigDecimal earnings =
                    rideRequestService.getCaptainEarnings(
                            principal.getName());

            return ResponseEntity.ok(
                    new EarningsResponse(true, earnings)
            );

        } catch (RuntimeException e) {
            return error(e);
        }
    }

    private void requireLogin(Principal principal) {
        if (principal == null) {
            throw new RuntimeException(
                    "Captain login required");
        }
    }

    private ResponseEntity<?> error(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiResponse(false, e.getMessage()));
    }

    // API RESPONSE
    public static class ApiResponse {

        private boolean success;
        private String message;
        private String customerMobileNumber;

        public ApiResponse(
                boolean success,
                String message) {
            this(success, message, null);
        }

        public ApiResponse(
                boolean success,
                String message,
                String customerMobileNumber) {
            this.success = success;
            this.message = message;
            this.customerMobileNumber =
                    customerMobileNumber;
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }

        public String getCustomerMobileNumber() {
            return customerMobileNumber;
        }
    }

    // CANCELLATION RESPONSE
    public static class CancellationResponse {

        private boolean success;
        private String message;
        private String status;
        private Integer captainCancellationCount;
        private Integer customerCancellationCount;

        public CancellationResponse(
                boolean success,
                String message,
                String status,
                Integer captainCancellationCount,
                Integer customerCancellationCount) {

            this.success = success;
            this.message = message;
            this.status = status;
            this.captainCancellationCount =
                    captainCancellationCount;
            this.customerCancellationCount =
                    customerCancellationCount;
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }

        public String getStatus() {
            return status;
        }

        public Integer getCaptainCancellationCount() {
            return captainCancellationCount;
        }

        public Integer getCustomerCancellationCount() {
            return customerCancellationCount;
        }
    }

    // RIDE COMPLETION RESPONSE
    public static class RideCompletionResponse {

        private boolean success;
        private String message;
        private Long rideId;
        private BigDecimal finalFare;
        private String paymentStatus;

        public RideCompletionResponse(
                boolean success,
                String message,
                Long rideId,
                BigDecimal finalFare,
                String paymentStatus) {

            this.success = success;
            this.message = message;
            this.rideId = rideId;
            this.finalFare = finalFare;
            this.paymentStatus = paymentStatus;
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }

        public Long getRideId() {
            return rideId;
        }

        public BigDecimal getFinalFare() {
            return finalFare;
        }

        public String getPaymentStatus() {
            return paymentStatus;
        }
    }

    // PAYMENT RESPONSE
    public static class PaymentResponse {

        private boolean success;
        private String message;
        private Long rideId;
        private BigDecimal finalFare;
        private String paymentStatus;

        public PaymentResponse(
                boolean success,
                String message,
                Long rideId,
                BigDecimal finalFare,
                String paymentStatus) {

            this.success = success;
            this.message = message;
            this.rideId = rideId;
            this.finalFare = finalFare;
            this.paymentStatus = paymentStatus;
        }

        public boolean isSuccess() {
            return success;
        }

        public String getMessage() {
            return message;
        }

        public Long getRideId() {
            return rideId;
        }

        public BigDecimal getFinalFare() {
            return finalFare;
        }

        public String getPaymentStatus() {
            return paymentStatus;
        }
    }

    // EARNINGS RESPONSE
    public static class EarningsResponse {

        private boolean success;
        private BigDecimal totalEarnings;

        public EarningsResponse(
                boolean success,
                BigDecimal totalEarnings) {

            this.success = success;
            this.totalEarnings = totalEarnings;
        }

        public boolean isSuccess() {
            return success;
        }

        public BigDecimal getTotalEarnings() {
            return totalEarnings;
        }
    }
}
