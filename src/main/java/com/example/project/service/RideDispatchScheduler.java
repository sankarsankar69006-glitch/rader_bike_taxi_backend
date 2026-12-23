
package com.example.project.service;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.example.project.entity.RideRequest;
import com.example.project.repository.RideRequestRepository;

@Component
public class RideDispatchScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(RideDispatchScheduler.class);

    private static final int OFFER_TIMEOUT_SECONDS = 30;

    private final RideRequestRepository rideRequestRepository;
    private final RideDispatchService rideDispatchService;

    public RideDispatchScheduler(
            RideRequestRepository rideRequestRepository,
            RideDispatchService rideDispatchService) {

        this.rideRequestRepository = rideRequestRepository;
        this.rideDispatchService = rideDispatchService;
    }

    @Scheduled(fixedDelay = 2000)
    public void processPendingRideOffers() {

        LocalDateTime cutoff =
                LocalDateTime.now()
                        .minusSeconds(OFFER_TIMEOUT_SECONDS);

        // STEP 1: Find offers that have expired.
        List<RideRequest> expiredRides =
                rideRequestRepository.findExpiredOffers(cutoff);

        for (RideRequest ride : expiredRides) {

            try {
                Long rideId = ride.getId();

                // Close the expired captain offer.
                // Customer booking remains REQUESTED.
                rideDispatchService.expireOffer(
                        rideId,
                        cutoff
                );

                // Send the same booking to the next eligible captain.
                // This executes after expireOffer transaction commits.
                rideDispatchService.dispatchNextCaptain(rideId);

            } catch (Exception exception) {

                log.error(
                        "Error processing expired ride offer #{}",
                        ride.getId(),
                        exception
                );
            }
        }

        // STEP 2: Find rides waiting for a captain.
        List<RideRequest> waitingRides =
                rideRequestRepository.findRidesWaitingForCaptain();

        for (RideRequest ride : waitingRides) {

            try {

                rideDispatchService.dispatchNextCaptain(
                        ride.getId()
                );

            } catch (Exception exception) {

                log.error(
                        "Error dispatching waiting ride #{}",
                        ride.getId(),
                        exception
                );
            }
        }
    }
}
