
package com.example.project.service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.example.project.controller.RideRequestController.RideResponse;
import com.example.project.entity.RideDecline;
import com.example.project.entity.RideRequest;
import com.example.project.entity.User;
import com.example.project.repository.RideDeclineRepository;
import com.example.project.repository.RideRequestRepository;
import com.example.project.repository.UserRepository;

@Service
public class RideDispatchService {

    private static final Logger log =
            LoggerFactory.getLogger(RideDispatchService.class);

    private final RideRequestRepository rideRequestRepository;
    private final RideDeclineRepository rideDeclineRepository;
    private final NearbyCaptainService nearbyCaptainService;
    private final RideNotificationService rideNotificationService;
    private final UserRepository userRepository;

    public RideDispatchService(
            RideRequestRepository rideRequestRepository,
            RideDeclineRepository rideDeclineRepository,
            NearbyCaptainService nearbyCaptainService,
            RideNotificationService rideNotificationService,
            UserRepository userRepository) {

        this.rideRequestRepository = rideRequestRepository;
        this.rideDeclineRepository = rideDeclineRepository;
        this.nearbyCaptainService = nearbyCaptainService;
        this.rideNotificationService = rideNotificationService;
        this.userRepository = userRepository;
    }

    // SEND OFFER TO THE NEXT ELIGIBLE CAPTAIN
    @Transactional
    public void dispatchNextCaptain(Long rideId) {

        RideRequest ride = rideRequestRepository
                .findByIdForUpdate(rideId)
                .orElse(null);

        if (ride == null
                || !"REQUESTED".equalsIgnoreCase(ride.getStatus())
                || ride.getAssignedCaptain() != null
                || ride.getOfferedCaptain() != null) {
            return;
        }

        // Collect captains who already declined or timed out.
        // These captains should not receive the same ride again.
        Set<Long> excludedCaptainIds = new HashSet<>();

        List<RideDecline> previousAttempts =
                rideDeclineRepository.findByRideId(rideId);

        for (RideDecline attempt : previousAttempts) {
            if (attempt.getCaptain() != null) {
                excludedCaptainIds.add(attempt.getCaptain().getId());
            }
        }

        List<NearbyCaptainService.NearbyCaptainResponse> captains =
                nearbyCaptainService.findNearbyCaptains(
                        ride.getPickupLatitude(),
                        ride.getPickupLongitude(),
                        excludedCaptainIds
                );

        if (captains == null || captains.isEmpty()) {
            log.info(
                    "No new eligible captain currently available for ride #{}. "
                    + "Ride remains REQUESTED.",
                    rideId
            );
            return;
        }

        // Select the nearest eligible captain.
        NearbyCaptainService.NearbyCaptainResponse nextCaptain =
                captains.get(0);

        Long captainId = nextCaptain.getCaptainId();

        User captain = userRepository.findById(captainId)
                .filter(user ->
                        "CAPTAIN".equalsIgnoreCase(user.getRole())
                        && "APPROVED".equalsIgnoreCase(
                                user.getVerificationStatus()))
                .orElse(null);

        if (captain == null) {
            log.warn(
                    "Captain #{} could not be loaded for ride #{}",
                    captainId,
                    rideId
            );
            return;
        }

        ride.setOfferedCaptain(captain);
        ride.setOfferSentAt(LocalDateTime.now());

        rideRequestRepository.save(ride);

        RideResponse response = new RideResponse(ride);

        afterCommit(() ->
                rideNotificationService.notifyCaptainRideOffer(
                        captainId,
                        response
                )
        );

        log.info(
                "Ride #{} offered to Captain #{}. Previously excluded captains: {}",
                rideId,
                captainId,
                excludedCaptainIds.size()
        );
    }

    // EXPIRE OFFER AFTER 30 SECONDS.
    // TIMEOUT DOES NOT CANCEL CUSTOMER BOOKING.
    @Transactional
    public void expireOffer(Long rideId, LocalDateTime cutoff) {

        RideRequest ride = rideRequestRepository
                .findByIdForUpdate(rideId)
                .orElse(null);

        if (ride == null
                || !"REQUESTED".equalsIgnoreCase(ride.getStatus())
                || ride.getOfferedCaptain() == null
                || ride.getOfferSentAt() == null
                || ride.getOfferSentAt().isAfter(cutoff)) {
            return;
        }

        User expiredCaptain = ride.getOfferedCaptain();
        Long expiredCaptainId = expiredCaptain.getId();

        // Record this captain as already attempted.
        if (!rideDeclineRepository.existsByRideIdAndCaptainId(
                rideId, expiredCaptainId)) {

            RideDecline timeoutRecord = new RideDecline();
            timeoutRecord.setRide(ride);
            timeoutRecord.setCaptain(expiredCaptain);

            rideDeclineRepository.saveAndFlush(timeoutRecord);
        }

        // Close only this captain's offer.
        // Keep customer ride REQUESTED.
        ride.setOfferedCaptain(null);
        ride.setOfferSentAt(null);

        // IMPORTANT:
        // Do not change ride status to CANCELLED here.
        // Do not use the number of declines/timeouts as cancellation count.

        rideRequestRepository.save(ride);

        afterCommit(() ->
                rideNotificationService.notifyCaptainOfferClosed(
                        expiredCaptainId,
                        rideId,
                        "RIDE_OFFER_EXPIRED",
                        "This ride offer has expired."
                )
        );

        log.info(
                "Ride #{} offer expired for Captain #{}. "
                + "Customer booking remains REQUESTED.",
                rideId,
                expiredCaptainId
        );
    }

    private void afterCommit(Runnable action) {

        if (TransactionSynchronizationManager.isSynchronizationActive()) {

            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            try {
                                action.run();
                            } catch (RuntimeException e) {
                                log.error("Ride notification failed", e);
                            }
                        }
                    }
            );

        } else {
            action.run();
        }
    }
}
