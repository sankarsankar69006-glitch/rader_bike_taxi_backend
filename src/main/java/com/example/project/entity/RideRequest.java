
package com.example.project.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import jakarta.persistence.*;

@Entity
@Table(name = "ride_requests")
public class RideRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_captain_id")
    private User assignedCaptain;

    // Captain who currently has the ride offer
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "offered_captain_id")
    private User offeredCaptain;

    // Time when the current offer was sent
    private LocalDateTime offerSentAt;

    private String pickupAddress;
    private Double pickupLatitude;
    private Double pickupLongitude;

    private String destinationAddress;
    private Double destinationLatitude;
    private Double destinationLongitude;

    private String status;

    private LocalDateTime arrivedAt;

    private String otpHash;

    @Column(length = 500)
    private String otpEncrypted;

    private LocalDateTime otpExpiresAt;

    private Boolean otpVerified = false;

    private LocalDateTime rideStartedAt;
    private LocalDateTime rideCompletedAt;

    @Column(precision = 10, scale = 3)
    private BigDecimal estimatedDistanceKm;

    @Column(precision = 10, scale = 2)
    private BigDecimal estimatedFare;

    @Column(precision = 10, scale = 3)
    private BigDecimal actualDistanceKm;

    @Column(precision = 10, scale = 2)
    private BigDecimal finalFare;

    private String paymentStatus = "PENDING";

    private LocalDateTime paymentCollectedAt;

    private Integer customerRating;

    @Column(length = 1000)
    private String customerFeedback;

    private Integer captainRating;

    private Integer captainCancellationCount = 0;

    private Integer customerCancellationCount = 0;

    private LocalDateTime createdAt;

    public RideRequest() {
    }

    @PrePersist
    public void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

        if (status == null || status.isBlank()) {
            status = "REQUESTED";
        }

        if (otpVerified == null) {
            otpVerified = false;
        }

        if (paymentStatus == null || paymentStatus.isBlank()) {
            paymentStatus = "PENDING";
        }

        if (captainCancellationCount == null) {
            captainCancellationCount = 0;
        }

        if (customerCancellationCount == null) {
            customerCancellationCount = 0;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Customer getCustomer() {
        return customer;
    }

    public void setCustomer(Customer customer) {
        this.customer = customer;
    }

    public User getAssignedCaptain() {
        return assignedCaptain;
    }

    public void setAssignedCaptain(User assignedCaptain) {
        this.assignedCaptain = assignedCaptain;
    }

    public User getOfferedCaptain() {
        return offeredCaptain;
    }

    public void setOfferedCaptain(User offeredCaptain) {
        this.offeredCaptain = offeredCaptain;
    }

    public LocalDateTime getOfferSentAt() {
        return offerSentAt;
    }

    public void setOfferSentAt(LocalDateTime offerSentAt) {
        this.offerSentAt = offerSentAt;
    }

    public String getPickupAddress() {
        return pickupAddress;
    }

    public void setPickupAddress(String pickupAddress) {
        this.pickupAddress = pickupAddress;
    }

    public Double getPickupLatitude() {
        return pickupLatitude;
    }

    public void setPickupLatitude(Double pickupLatitude) {
        this.pickupLatitude = pickupLatitude;
    }

    public Double getPickupLongitude() {
        return pickupLongitude;
    }

    public void setPickupLongitude(Double pickupLongitude) {
        this.pickupLongitude = pickupLongitude;
    }

    public String getDestinationAddress() {
        return destinationAddress;
    }

    public void setDestinationAddress(String destinationAddress) {
        this.destinationAddress = destinationAddress;
    }

    public Double getDestinationLatitude() {
        return destinationLatitude;
    }

    public void setDestinationLatitude(Double destinationLatitude) {
        this.destinationLatitude = destinationLatitude;
    }

    public Double getDestinationLongitude() {
        return destinationLongitude;
    }

    public void setDestinationLongitude(Double destinationLongitude) {
        this.destinationLongitude = destinationLongitude;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getArrivedAt() {
        return arrivedAt;
    }

    public void setArrivedAt(LocalDateTime arrivedAt) {
        this.arrivedAt = arrivedAt;
    }

    public String getOtpHash() {
        return otpHash;
    }

    public void setOtpHash(String otpHash) {
        this.otpHash = otpHash;
    }

    public String getOtpEncrypted() {
        return otpEncrypted;
    }

    public void setOtpEncrypted(String otpEncrypted) {
        this.otpEncrypted = otpEncrypted;
    }

    public LocalDateTime getOtpExpiresAt() {
        return otpExpiresAt;
    }

    public void setOtpExpiresAt(LocalDateTime otpExpiresAt) {
        this.otpExpiresAt = otpExpiresAt;
    }

    public Boolean getOtpVerified() {
        return otpVerified;
    }

    public void setOtpVerified(Boolean otpVerified) {
        this.otpVerified = otpVerified;
    }

    public LocalDateTime getRideStartedAt() {
        return rideStartedAt;
    }

    public void setRideStartedAt(LocalDateTime rideStartedAt) {
        this.rideStartedAt = rideStartedAt;
    }

    public LocalDateTime getRideCompletedAt() {
        return rideCompletedAt;
    }

    public void setRideCompletedAt(LocalDateTime rideCompletedAt) {
        this.rideCompletedAt = rideCompletedAt;
    }

    public BigDecimal getEstimatedDistanceKm() {
        return estimatedDistanceKm;
    }

    public void setEstimatedDistanceKm(BigDecimal estimatedDistanceKm) {
        this.estimatedDistanceKm = estimatedDistanceKm;
    }

    public BigDecimal getEstimatedFare() {
        return estimatedFare;
    }

    public void setEstimatedFare(BigDecimal estimatedFare) {
        this.estimatedFare = estimatedFare;
    }

    public BigDecimal getActualDistanceKm() {
        return actualDistanceKm;
    }

    public void setActualDistanceKm(BigDecimal actualDistanceKm) {
        this.actualDistanceKm = actualDistanceKm;
    }

    public BigDecimal getFinalFare() {
        return finalFare;
    }

    public void setFinalFare(BigDecimal finalFare) {
        this.finalFare = finalFare;
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public LocalDateTime getPaymentCollectedAt() {
        return paymentCollectedAt;
    }

    public void setPaymentCollectedAt(LocalDateTime paymentCollectedAt) {
        this.paymentCollectedAt = paymentCollectedAt;
    }

    public Integer getCustomerRating() {
        return customerRating;
    }

    public void setCustomerRating(Integer customerRating) {
        this.customerRating = customerRating;
    }

    public String getCustomerFeedback() {
        return customerFeedback;
    }

    public void setCustomerFeedback(String customerFeedback) {
        this.customerFeedback = customerFeedback;
    }

    public Integer getCaptainRating() {
        return captainRating;
    }

    public void setCaptainRating(Integer captainRating) {
        this.captainRating = captainRating;
    }

    public Integer getCaptainCancellationCount() {
        return captainCancellationCount;
    }

    public void setCaptainCancellationCount(Integer captainCancellationCount) {
        this.captainCancellationCount = captainCancellationCount;
    }

    public Integer getCustomerCancellationCount() {
        return customerCancellationCount;
    }

    public void setCustomerCancellationCount(Integer customerCancellationCount) {
        this.customerCancellationCount = customerCancellationCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
