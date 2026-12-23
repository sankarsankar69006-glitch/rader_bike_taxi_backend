
package com.example.project.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.example.project.repository.UserRepository;

@Service
public class RideNotificationService {

    private final SimpMessagingTemplate messagingTemplate;
    private final UserRepository userRepository;

    public RideNotificationService(
            SimpMessagingTemplate messagingTemplate,
            UserRepository userRepository) {

        this.messagingTemplate = messagingTemplate;
        this.userRepository = userRepository;
    }

    // SEND RIDE OFFER TO ONE CAPTAIN ONLY
    public void notifyCaptainRideOffer(
            Long captainId,
            Object rideDetails) {

        if (captainId == null || rideDetails == null) {
            return;
        }

        userRepository.findById(captainId)
                .filter(user ->
                        "CAPTAIN".equalsIgnoreCase(user.getRole())
                        && "APPROVED".equalsIgnoreCase(
                                user.getVerificationStatus()))
                .ifPresent(user -> {

                    messagingTemplate.convertAndSendToUser(
                            user.getEmail(),
                            "/queue/rides",
                            rideDetails);

                    System.out.println(
                            "Ride offer sent to Captain: "
                            + captainId);
                });
    }

    // STOP OLD CAPTAIN'S INCOMING RIDE ALARM
    public void notifyCaptainOfferClosed(
            Long captainId,
            Long rideId,
            String type,
            String message) {

        if (captainId == null || rideId == null) {
            return;
        }

        userRepository.findById(captainId)
                .ifPresent(user -> {

                    Map<String, Object> notification =
                            new HashMap<>();

                    notification.put("type", type);
                    notification.put("rideId", rideId);
                    notification.put("message", message);

                    messagingTemplate.convertAndSendToUser(
                            user.getEmail(),
                            "/queue/rides",
                            notification);
                });
    }

    // NOTIFY PREVIOUS CAPTAIN WHEN CUSTOMER CANCELS ACCEPTED RIDE
    public void notifyCustomerCancelledRide(
            String captainEmail,
            Long rideId) {

        if (captainEmail == null || captainEmail.isBlank()) {
            return;
        }

        Map<String, Object> notification =
                new HashMap<>();

        notification.put("type", "CUSTOMER_CANCELLED_RIDE");
        notification.put("rideId", rideId);

        notification.put(
                "message",
                "Sorry, we've cancelled your ride. You can place your next order!");

        messagingTemplate.convertAndSendToUser(
                captainEmail,
                "/queue/rides",
                notification);

        System.out.println(
                "Customer cancellation notification sent to Captain: "
                + captainEmail
                + ", Ride ID: "
                + rideId);
    }
}
