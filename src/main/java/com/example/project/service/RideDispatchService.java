
package com.example.project.service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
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
    private final ObjectProvider<RideDispatchService> selfProvider;

    public RideDispatchService(
            RideRequestRepository rideRequestRepository,
            RideDeclineRepository rideDeclineRepository,
            NearbyCaptainService nearbyCaptainService,
            RideNotificationService rideNotificationService,
            UserRepository userRepository,
            ObjectProvider<RideDispatchService> selfProvider) {

        this.rideRequestRepository = rideRequestRepository;
        this.rideDeclineRepository = rideDeclineRepository;
        this.nearbyCaptainService = nearbyCaptainService;
        this.rideNotificationService = rideNotificationService;
        this.userRepository = userRepository;
        this.selfProvider = selfProvider;
    }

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
                    "[RADER-DISPATCH] Ride #{}: No eligible captain. "
                    + "Excluded IDs: {}. Booking remains REQUESTED.",
                    rideId,
                    excludedCaptainIds
            );
            return;
        }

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
                    "[RADER-DISPATCH] Captain #{} unavailable for ride #{}",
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
                "[RADER-DISPATCH] Ride #{} offered to Captain #{}. "
                + "Excluded IDs: {}",
                rideId,
                captainId,
                excludedCaptainIds
        );
    }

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

        if (!rideDeclineRepository.existsByRideIdAndCaptainId(
                rideId, expiredCaptainId)) {

            RideDecline timeoutRecord = new RideDecline();
            timeoutRecord.setRide(ride);
            timeoutRecord.setCaptain(expiredCaptain);
            timeoutRecord.setReason("OFFER_TIMEOUT");

            rideDeclineRepository.save(timeoutRecord);
        }

        ride.setOfferedCaptain(null);
        ride.setOfferSentAt(null);

        rideRequestRepository.save(ride);

        afterCommit(() -> {

            rideNotificationService.notifyCaptainOfferClosed(
                    expiredCaptainId,
                    rideId,
                    "RIDE_OFFER_EXPIRED",
                    "This ride offer has expired."
            );

            // Call through Spring proxy so @Transactional is applied.
            selfProvider.getObject().dispatchNextCaptain(rideId);
        });

        log.info(
                "[RADER-DISPATCH] Ride #{} offer expired for Captain #{}. "
                + "Booking remains REQUESTED.",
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
                                log.error(
                                        "Ride notification/dispatch failed",
                                        e
                                );
                            }
                        }
                    }
            );

        } else {
            action.run();
        }
    }
}
