
package com.example.project.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.example.project.entity.CaptainLocation;
import com.example.project.entity.Customer;
import com.example.project.entity.RideDecline;
import com.example.project.entity.RideLocation;
import com.example.project.entity.RideRequest;
import com.example.project.entity.User;

import com.example.project.repository.CaptainLocationRepository;
import com.example.project.repository.CustomerRepository;
import com.example.project.repository.RideDeclineRepository;
import com.example.project.repository.RideLocationRepository;
import com.example.project.repository.RideRequestRepository;
import com.example.project.repository.UserRepository;

@Service
public class RideRequestService {

    private static final double BASE_FARE = 20.0;
    private static final double FARE_PER_KM = 13.0;
    private static final double EARTH_RADIUS_KM = 6371.0;
    private static final double GPS_NOISE_LIMIT_KM = 0.005;
    private static final double MIN_RELIABLE_GPS_DISTANCE_KM = 0.100;
    private static final double FALLBACK_ROAD_MULTIPLIER = 1.3;

    private static final int OTP_EXPIRY_MINUTES = 10;
    private static final int MAX_CUSTOMER_CANCELLATIONS = 3;
    private static final int MAX_CAPTAIN_CANCELLATIONS = 3;

    private static final String REASON_DECLINED = "DECLINED";
    private static final String REASON_CUSTOMER_CANCELLED = "CUSTOMER_CANCELLED";
    private static final String REASON_CAPTAIN_CANCELLED = "CAPTAIN_CANCELLED";

    private static final List<String> OSRM_SERVERS = List.of(
            "https://router.project-osrm.org/route/v1/driving/",
            "https://routing.openstreetmap.de/routed-car/route/v1/driving/"
    );

    private static final Pattern DISTANCE_PATTERN = Pattern.compile(
            "\"distance\"\\s*:\\s*([0-9]+(?:\\.[0-9]+)?)"
    );

    private static final HttpClient HTTP_CLIENT =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

    private final RideRequestRepository rideRequestRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final RideDeclineRepository rideDeclineRepository;
    private final NearbyCaptainService nearbyCaptainService;
    private final RideLocationRepository rideLocationRepository;
    private final CaptainLocationRepository captainLocationRepository;
    private final OtpEncryptionService otpEncryptionService;
    private final RideNotificationService rideNotificationService;
    private final RideDispatchService rideDispatchService;

    public RideRequestService(
            RideRequestRepository rideRequestRepository,
            CustomerRepository customerRepository,
            UserRepository userRepository,
            RideDeclineRepository rideDeclineRepository,
            NearbyCaptainService nearbyCaptainService,
            RideLocationRepository rideLocationRepository,
            CaptainLocationRepository captainLocationRepository,
            OtpEncryptionService otpEncryptionService,
            RideNotificationService rideNotificationService,
            RideDispatchService rideDispatchService) {

        this.rideRequestRepository = rideRequestRepository;
        this.customerRepository = customerRepository;
        this.userRepository = userRepository;
        this.rideDeclineRepository = rideDeclineRepository;
        this.nearbyCaptainService = nearbyCaptainService;
        this.rideLocationRepository = rideLocationRepository;
        this.captainLocationRepository = captainLocationRepository;
        this.otpEncryptionService = otpEncryptionService;
        this.rideNotificationService = rideNotificationService;
        this.rideDispatchService = rideDispatchService;
    }

    // CREATE RIDE REQUEST
    @Transactional
    public RideRequest createRideRequest(
            Long customerId,
            String pickupAddress,
            Double pickupLatitude,
            Double pickupLongitude,
            String destinationAddress,
            Double destinationLatitude,
            Double destinationLongitude) {

        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() ->
                        new RuntimeException("Customer not found"));

        if (!customer.isMobileVerified()) {
            throw new RuntimeException(
                    "Customer mobile number is not verified");
        }

        if (pickupAddress == null || pickupAddress.isBlank()
                || destinationAddress == null
                || destinationAddress.isBlank()) {
            throw new RuntimeException(
                    "Pickup and destination are required");
        }

        if (!isValidCoordinate(pickupLatitude, -90, 90)
                || !isValidCoordinate(destinationLatitude, -90, 90)
                || !isValidCoordinate(pickupLongitude, -180, 180)
                || !isValidCoordinate(destinationLongitude, -180, 180)) {
            throw new RuntimeException(
                    "Invalid location coordinates");
        }

        double roadDistanceKm = calculateRoadDistance(
                pickupLatitude,
                pickupLongitude,
                destinationLatitude,
                destinationLongitude);

        BigDecimal estimatedDistance =
                BigDecimal.valueOf(roadDistanceKm)
                        .setScale(3, RoundingMode.HALF_UP);

        BigDecimal estimatedFare = calculateFare(roadDistanceKm);

        RideRequest rideRequest = new RideRequest();

        rideRequest.setCustomer(customer);
        rideRequest.setPickupAddress(pickupAddress);
        rideRequest.setPickupLatitude(pickupLatitude);
        rideRequest.setPickupLongitude(pickupLongitude);
        rideRequest.setDestinationAddress(destinationAddress);
        rideRequest.setDestinationLatitude(destinationLatitude);
        rideRequest.setDestinationLongitude(destinationLongitude);
        rideRequest.setEstimatedDistanceKm(estimatedDistance);
        rideRequest.setEstimatedFare(estimatedFare);
        rideRequest.setStatus("REQUESTED");

        rideRequest.setCaptainCancellationCount(0);
        rideRequest.setCustomerCancellationCount(0);
        rideRequest.setOfferedCaptain(null);
        rideRequest.setOfferSentAt(null);

        return rideRequestRepository.save(rideRequest);
    }

    // CALCULATE ROAD DISTANCE WITH AUTOMATIC FALLBACK
    private double calculateRoadDistance(
            double pickupLatitude,
            double pickupLongitude,
            double destinationLatitude,
            double destinationLongitude) {

        for (String server : OSRM_SERVERS) {

            try {
                double distance = requestOsrmDistance(
                        server,
                        pickupLatitude,
                        pickupLongitude,
                        destinationLatitude,
                        destinationLongitude);

                if (distance > 0 && Double.isFinite(distance)) {
                    System.out.println(
                            "[RADER-OSRM] Road distance successfully calculated: "
                            + distance + " KM");

                    return distance;
                }

            } catch (InterruptedException e) {

                Thread.currentThread().interrupt();

                System.err.println(
                        "[RADER-OSRM] Request interrupted: "
                        + e.getMessage());

                break;

            } catch (Exception e) {

                System.err.println(
                        "[RADER-OSRM] Server failed: "
                        + server
                        + " | "
                        + e.getClass().getSimpleName()
                        + " | "
                        + e.getMessage());
            }
        }

        double straightDistance = calculateDistance(
                pickupLatitude,
                pickupLongitude,
                destinationLatitude,
                destinationLongitude);

        if (!Double.isFinite(straightDistance)
                || straightDistance <= 0) {
            throw new RuntimeException(
                    "Unable to calculate distance for selected locations.");
        }

        double estimatedRoadDistance =
                straightDistance * FALLBACK_ROAD_MULTIPLIER;

        System.err.println(
                "[RADER-OSRM] Both routing servers unavailable. "
                + "Using approximate fallback distance: "
                + estimatedRoadDistance
                + " KM");

        return estimatedRoadDistance;
    }

    // REQUEST DISTANCE FROM ONE OSRM SERVER
    private double requestOsrmDistance(
            String server,
            double pickupLatitude,
            double pickupLongitude,
            double destinationLatitude,
            double destinationLongitude)
            throws Exception {

        String url = String.format(
                Locale.ROOT,
                "%s%.6f,%.6f;%.6f,%.6f?overview=false",
                server,
                pickupLongitude,
                pickupLatitude,
                destinationLongitude,
                destinationLatitude);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(15))
                .header("User-Agent", "RADER-Ride-App/1.0")
                .header("Accept", "application/json")
                .GET()
                .build();

        System.out.println(
                "[RADER-OSRM] Requesting route: " + server);

        HttpResponse<String> response = HTTP_CLIENT.send(
                request,
                HttpResponse.BodyHandlers.ofString());

        System.out.println(
                "[RADER-OSRM] HTTP Status: "
                + response.statusCode());

        if (response.statusCode() != 200) {
            throw new RuntimeException(
                    "OSRM HTTP status: "
                    + response.statusCode());
        }

        String json = response.body();

        if (json == null || !json.contains("\"code\":\"Ok\"")) {
            throw new RuntimeException(
                    "OSRM returned an invalid route response");
        }

        Matcher matcher = DISTANCE_PATTERN.matcher(json);

        if (!matcher.find()) {
            throw new RuntimeException(
                    "OSRM distance field is missing");
        }

        double distanceMeters =
                Double.parseDouble(matcher.group(1));

        if (!Double.isFinite(distanceMeters)
                || distanceMeters <= 0) {
            throw new RuntimeException(
                    "Invalid OSRM distance");
        }

        return distanceMeters / 1000.0;
    }

    // CAPTAIN ACCEPT RIDE
    @Transactional
    public RideRequest acceptRide(Long rideId, String captainEmail) {

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        if (!"REQUESTED".equalsIgnoreCase(ride.getStatus())
                || ride.getAssignedCaptain() != null) {
            throw new RuntimeException(
                    "Ride already accepted by another captain");
        }

        if (ride.getOfferedCaptain() == null
                || !ride.getOfferedCaptain().getId()
                        .equals(captain.getId())) {
            throw new RuntimeException(
                    "This ride offer is not assigned to you");
        }

        if (isCaptainExcluded(rideId, captain.getId())) {
            throw new RuntimeException(
                    "You have already declined or cancelled this ride");
        }

        List<NearbyCaptainService.NearbyCaptainResponse> nearbyCaptains =
                nearbyCaptainService.findNearbyCaptains(
                        ride.getPickupLatitude(),
                        ride.getPickupLongitude(),
                        getExcludedCaptainIds(rideId));

        boolean isNearby = nearbyCaptains != null
                && nearbyCaptains.stream()
                        .anyMatch(c ->
                                c.getCaptainId().equals(captain.getId()));

        if (!isNearby) {
            throw new RuntimeException(
                    "You are not an eligible nearby captain for this ride");
        }

        ride.setAssignedCaptain(captain);
        ride.setStatus("ACCEPTED");

        ride.setOfferedCaptain(null);
        ride.setOfferSentAt(null);

        return rideRequestRepository.save(ride);
    }

    // CAPTAIN DECLINE RIDE BEFORE ACCEPTANCE
    @Transactional
    public void declineRide(Long rideId, String captainEmail) {

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        if (!"REQUESTED".equalsIgnoreCase(ride.getStatus())
                || ride.getAssignedCaptain() != null) {
            throw new RuntimeException(
                    "This ride is no longer available");
        }

        if (ride.getOfferedCaptain() == null
                || !ride.getOfferedCaptain().getId()
                        .equals(captain.getId())) {
            throw new RuntimeException(
                    "This ride offer is not assigned to you");
        }

        if (isCaptainExcluded(rideId, captain.getId())) {
            throw new RuntimeException(
                    "You have already declined this ride");
        }

        RideDecline decline = new RideDecline();
        decline.setRide(ride);
        decline.setCaptain(captain);
        decline.setReason(REASON_DECLINED);

        rideDeclineRepository.save(decline);

        ride.setOfferedCaptain(null);
        ride.setOfferSentAt(null);
        ride.setStatus("REQUESTED");

        rideRequestRepository.save(ride);

        afterCommit(() ->
                rideDispatchService.dispatchNextCaptain(rideId));
    }

    // CUSTOMER CANCEL ACCEPTED RIDE
    @Transactional
    public RideRequest cancelCustomerRide(
            Long customerId,
            Long rideId) {

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        if (ride.getCustomer() == null
                || !ride.getCustomer().getId().equals(customerId)) {
            throw new RuntimeException(
                    "You are not authorized to cancel this ride");
        }

        if (!"ACCEPTED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "You can cancel only after a captain accepts the ride");
        }

        User assignedCaptain = ride.getAssignedCaptain();

        if (assignedCaptain == null) {
            throw new RuntimeException(
                    "No captain is assigned to this ride");
        }

        String previousCaptainEmail = assignedCaptain.getEmail();
        Long cancelledRideId = ride.getId();

        saveRideDeclineIfNotExists(
                ride,
                assignedCaptain,
                REASON_CUSTOMER_CANCELLED);

        int count = ride.getCustomerCancellationCount() == null
                ? 0
                : ride.getCustomerCancellationCount();

        ride.setCustomerCancellationCount(count + 1);

        clearAssignedCaptainAndOtp(ride);

        boolean customerLimitReached =
                ride.getCustomerCancellationCount()
                >= MAX_CUSTOMER_CANCELLATIONS;

        if (customerLimitReached) {
            ride.setStatus("CANCELLED");
        } else {
            ride.setStatus("REQUESTED");
        }

        RideRequest savedRide = rideRequestRepository.save(ride);

        afterCommit(() -> {

            if (previousCaptainEmail != null
                    && !previousCaptainEmail.isBlank()) {
                try {
                    rideNotificationService.notifyCustomerCancelledRide(
                            previousCaptainEmail,
                            cancelledRideId);
                } catch (RuntimeException exception) {
                    System.err.println(
                            "Captain cancellation notification failed: "
                            + exception.getMessage());
                }
            }

            if (!customerLimitReached) {
                rideDispatchService.dispatchNextCaptain(cancelledRideId);
            }
        });

        return savedRide;
    }

    // CAPTAIN CANCEL ACCEPTED RIDE
    @Transactional
    public RideRequest cancelCaptainRide(
            Long rideId,
            String captainEmail) {

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        verifyAssignedCaptain(ride, captain);

        if (!"ACCEPTED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "You can cancel only an accepted ride before arrival");
        }

        saveRideDeclineIfNotExists(
                ride,
                captain,
                REASON_CAPTAIN_CANCELLED);

        int count = ride.getCaptainCancellationCount() == null
                ? 0
                : ride.getCaptainCancellationCount();

        ride.setCaptainCancellationCount(count + 1);

        clearAssignedCaptainAndOtp(ride);

        boolean captainCancellationLimitReached =
                ride.getCaptainCancellationCount()
                >= MAX_CAPTAIN_CANCELLATIONS;

        if (captainCancellationLimitReached) {
            ride.setStatus("CANCELLED");
        } else {
            ride.setStatus("REQUESTED");
        }

        RideRequest savedRide = rideRequestRepository.save(ride);

        if (!captainCancellationLimitReached) {
            afterCommit(() ->
                    rideDispatchService.dispatchNextCaptain(rideId));
        }

        return savedRide;
    }

    // SAVE CAPTAIN IN EXCLUSION LIST WITH REASON
    // Existing timeout record is updated instead of inserting a duplicate.
    private void saveRideDeclineIfNotExists(
            RideRequest ride,
            User captain,
            String reason) {

        List<RideDecline> records =
                rideDeclineRepository.findByRideId(ride.getId());

        for (RideDecline record : records) {

            if (record.getCaptain() != null
                    && record.getCaptain().getId().equals(captain.getId())) {

                record.setReason(reason);
                rideDeclineRepository.save(record);
                return;
            }
        }

        RideDecline decline = new RideDecline();
        decline.setRide(ride);
        decline.setCaptain(captain);
        decline.setReason(reason);

        rideDeclineRepository.save(decline);
    }

    // CHECK WHETHER CAPTAIN IS EXCLUDED FROM THIS RIDE
    private boolean isCaptainExcluded(Long rideId, Long captainId) {

        List<RideDecline> records =
                rideDeclineRepository.findByRideId(rideId);

        for (RideDecline record : records) {

            if (record.getCaptain() != null
                    && record.getCaptain().getId().equals(captainId)) {
                return true;
            }
        }

        return false;
    }

    // GET ALL CAPTAINS WHO ALREADY ATTEMPTED THIS RIDE
    private Set<Long> getExcludedCaptainIds(Long rideId) {

        Set<Long> excludedCaptainIds = new HashSet<>();

        List<RideDecline> records =
                rideDeclineRepository.findByRideId(rideId);

        for (RideDecline record : records) {

            if (record.getCaptain() != null) {
                excludedCaptainIds.add(
                        record.getCaptain().getId());
            }
        }

        return excludedCaptainIds;
    }

    // CLEAR PREVIOUS CAPTAIN AND OTP DETAILS
    private void clearAssignedCaptainAndOtp(RideRequest ride) {

        ride.setAssignedCaptain(null);
        ride.setOfferedCaptain(null);
        ride.setOfferSentAt(null);

        ride.setOtpHash(null);
        ride.setOtpEncrypted(null);
        ride.setOtpExpiresAt(null);
        ride.setOtpVerified(false);
        ride.setArrivedAt(null);
    }

    // RUN ACTION ONLY AFTER DATABASE TRANSACTION COMMITS
    private void afterCommit(Runnable action) {

        if (TransactionSynchronizationManager.isSynchronizationActive()) {

            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {

                        @Override
                        public void afterCommit() {
                            try {
                                action.run();
                            } catch (RuntimeException exception) {
                                System.err.println(
                                        "Ride after-commit action failed: "
                                        + exception.getMessage());
                            }
                        }
                    });

        } else {
            action.run();
        }
    }

    // CAPTAIN ARRIVED AT PICKUP
    @Transactional
    public RideRequest markCaptainArrived(
            Long rideId,
            String captainEmail) {

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        verifyAssignedCaptain(ride, captain);

        if (!"ACCEPTED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "Only accepted rides can be marked as arrived");
        }

        String otp = otpEncryptionService.generateOtp();

        ride.setOtpHash(hashOtp(otp));
        ride.setOtpEncrypted(otpEncryptionService.encrypt(otp));
        ride.setOtpExpiresAt(
                LocalDateTime.now().plusMinutes(OTP_EXPIRY_MINUTES));
        ride.setOtpVerified(false);
        ride.setArrivedAt(LocalDateTime.now());
        ride.setStatus("ARRIVED");

        return rideRequestRepository.save(ride);
    }

    // CUSTOMER ONLY: GET RIDE OTP
    @Transactional(readOnly = true)
    public String getCustomerRideOtp(
            Long customerId,
            Long rideId) {

        RideRequest ride = rideRequestRepository.findById(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        if (ride.getCustomer() == null
                || !ride.getCustomer().getId().equals(customerId)) {
            throw new RuntimeException(
                    "You are not authorized to view this ride OTP");
        }

        if (!"ARRIVED".equalsIgnoreCase(ride.getStatus())
                || ride.getArrivedAt() == null) {
            throw new RuntimeException(
                    "Captain has not arrived at pickup location");
        }

        if (Boolean.TRUE.equals(ride.getOtpVerified())) {
            throw new RuntimeException(
                    "Ride OTP has already been verified");
        }

        if (ride.getOtpExpiresAt() == null
                || LocalDateTime.now().isAfter(ride.getOtpExpiresAt())) {
            throw new RuntimeException("Ride OTP has expired");
        }

        if (ride.getOtpEncrypted() == null
                || ride.getOtpEncrypted().isBlank()) {
            throw new RuntimeException("Ride OTP is unavailable");
        }

        return otpEncryptionService.decrypt(
                ride.getOtpEncrypted());
    }

    // CAPTAIN: VERIFY CUSTOMER OTP
    @Transactional
    public RideRequest verifyRideOtp(
            Long rideId,
            String captainEmail,
            String enteredOtp) {

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        verifyAssignedCaptain(ride, captain);

        if (!"ARRIVED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "Captain must arrive before OTP verification");
        }

        if (Boolean.TRUE.equals(ride.getOtpVerified())) {
            throw new RuntimeException(
                    "OTP has already been verified");
        }

        if (enteredOtp == null
                || !enteredOtp.matches("[0-9]{6}")) {
            throw new RuntimeException(
                    "Enter a valid 6-digit OTP");
        }

        if (ride.getOtpExpiresAt() == null
                || LocalDateTime.now().isAfter(ride.getOtpExpiresAt())) {
            throw new RuntimeException("Ride OTP has expired");
        }

        String enteredHash = hashOtp(enteredOtp);
        String storedHash = ride.getOtpHash();

        if (storedHash == null
                || !MessageDigest.isEqual(
                        enteredHash.getBytes(StandardCharsets.UTF_8),
                        storedHash.getBytes(StandardCharsets.UTF_8))) {
            throw new RuntimeException("Invalid OTP");
        }

        ride.setOtpVerified(true);
        ride.setOtpHash(null);
        ride.setOtpEncrypted(null);
        ride.setOtpExpiresAt(null);

        return rideRequestRepository.save(ride);
    }

    // HASH OTP USING SHA-256
    private String hashOtp(String otp) {

        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");

            byte[] hash =
                    digest.digest(otp.getBytes(StandardCharsets.UTF_8));

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "Unable to hash ride OTP", e);
        }
    }

    // CAPTAIN START RIDE - OTP REQUIRED
    @Transactional
    public RideRequest startRide(
            Long rideId,
            String captainEmail) {

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        verifyAssignedCaptain(ride, captain);

        if (!"ARRIVED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "Captain must arrive before starting the ride");
        }

        if (!Boolean.TRUE.equals(ride.getOtpVerified())) {
            throw new RuntimeException(
                    "Customer OTP verification is required before starting ride");
        }

        List<RideLocation> oldPoints =
                rideLocationRepository
                        .findByRideIdOrderByRecordedAtAsc(rideId);

        if (oldPoints != null && !oldPoints.isEmpty()) {
            rideLocationRepository.deleteAll(oldPoints);
        }

        ride.setStatus("RIDE_STARTED");
        ride.setRideStartedAt(LocalDateTime.now());

        rideRequestRepository.save(ride);

        saveCurrentCaptainLocation(ride, captain);

        return rideRequestRepository.save(ride);
    }

    // CAPTAIN COMPLETE RIDE
    @Transactional
    public RideRequest completeRide(
            Long rideId,
            String captainEmail) {

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        verifyAssignedCaptain(ride, captain);

        if (!"RIDE_STARTED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "Only started rides can be completed");
        }

        saveCurrentCaptainLocation(ride, captain);

        List<RideLocation> points =
                rideLocationRepository
                        .findByRideIdOrderByRecordedAtAsc(rideId);

        double gpsDistanceKm = 0.0;

        if (points != null && points.size() >= 2) {
            gpsDistanceKm = calculateTravelledDistance(points);
        }

        double finalDistanceKm;

        if (gpsDistanceKm >= MIN_RELIABLE_GPS_DISTANCE_KM) {
            finalDistanceKm = gpsDistanceKm;
        } else {
            if (ride.getEstimatedDistanceKm() == null
                    || ride.getEstimatedDistanceKm().doubleValue() <= 0) {
                throw new RuntimeException(
                        "GPS tracking is unavailable and estimated distance "
                        + "is also missing. Please check ride location data.");
            }

            finalDistanceKm =
                    ride.getEstimatedDistanceKm().doubleValue();
        }

        BigDecimal actualDistance =
                BigDecimal.valueOf(finalDistanceKm)
                        .setScale(3, RoundingMode.HALF_UP);

        BigDecimal finalFare = calculateFare(finalDistanceKm);

        ride.setActualDistanceKm(actualDistance);
        ride.setFinalFare(finalFare);
        ride.setRideCompletedAt(LocalDateTime.now());
        ride.setStatus("COMPLETED");

        return rideRequestRepository.save(ride);
    }

    // CAPTAIN COLLECT FARE
    @Transactional
    public RideRequest collectFare(
            Long rideId,
            String captainEmail) {

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        verifyAssignedCaptain(ride, captain);

        if (!"COMPLETED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "Fare can only be collected after ride completion");
        }

        if ("PAID".equalsIgnoreCase(ride.getPaymentStatus())) {
            return ride;
        }

        if (ride.getFinalFare() == null
                || ride.getFinalFare().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("Invalid ride fare");
        }

        ride.setPaymentStatus("PAID");
        ride.setPaymentCollectedAt(LocalDateTime.now());

        return rideRequestRepository.save(ride);
    }

    // CAPTAIN RATE CUSTOMER
    @Transactional
    public RideRequest rateCustomer(
            Long rideId,
            String captainEmail,
            Integer rating) {

        if (rating == null || rating < 1 || rating > 5) {
            throw new RuntimeException(
                    "Customer rating must be between 1 and 5");
        }

        User captain = getApprovedCaptain(captainEmail);

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        verifyAssignedCaptain(ride, captain);

        if (!"COMPLETED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "Only completed rides can be rated");
        }

        if (!"PAID".equalsIgnoreCase(ride.getPaymentStatus())) {
            throw new RuntimeException(
                    "Please collect fare before rating the customer");
        }

        if (ride.getCustomerRating() != null) {
            throw new RuntimeException(
                    "Customer has already been rated for this ride");
        }

        ride.setCustomerRating(rating);

        return rideRequestRepository.save(ride);
    }

    // CUSTOMER RATE CAPTAIN
    @Transactional
    public RideRequest rateCaptain(
            Long customerId,
            Long rideId,
            Integer rating) {

        if (rating == null || rating < 1 || rating > 5) {
            throw new RuntimeException(
                    "Captain rating must be between 1 and 5");
        }

        RideRequest ride = rideRequestRepository.findByIdForUpdate(rideId)
                .orElseThrow(() ->
                        new RuntimeException("Ride not found"));

        if (ride.getCustomer() == null
                || !ride.getCustomer().getId().equals(customerId)) {
            throw new RuntimeException(
                    "You are not authorized to rate this ride");
        }

        if (!"COMPLETED".equalsIgnoreCase(ride.getStatus())) {
            throw new RuntimeException(
                    "Only completed rides can be rated");
        }

        if (ride.getAssignedCaptain() == null) {
            throw new RuntimeException(
                    "No captain assigned to this ride");
        }

        if (ride.getCaptainRating() != null) {
            throw new RuntimeException(
                    "You have already rated this captain");
        }

        ride.setCaptainRating(rating);

        return rideRequestRepository.save(ride);
    }

    // GET CAPTAIN EARNINGS - NO WALLET CREDIT
    @Transactional(readOnly = true)
    public BigDecimal getCaptainEarnings(String captainEmail) {

        User captain = getApprovedCaptain(captainEmail);

        BigDecimal earnings =
                rideRequestRepository.getTotalCollectedEarnings(
                        captain.getId());

        return earnings != null
                ? earnings
                : BigDecimal.ZERO;
    }

    // CALCULATE FARE
    private BigDecimal calculateFare(double distanceKm) {

        double fare = BASE_FARE + (FARE_PER_KM * distanceKm);

        return BigDecimal.valueOf(fare)
                .setScale(0, RoundingMode.HALF_UP);
    }

    // SAVE CURRENT CAPTAIN GPS POINT
    private void saveCurrentCaptainLocation(
            RideRequest ride,
            User captain) {

        CaptainLocation currentLocation =
                captainLocationRepository
                        .findByUserId(captain.getId())
                        .orElse(null);

        if (currentLocation == null
                || currentLocation.getUpdatedAt() == null) {
            return;
        }

        if (currentLocation.getUpdatedAt()
                .isBefore(LocalDateTime.now().minusMinutes(2))) {
            return;
        }

        double latitude = currentLocation.getLatitude();
        double longitude = currentLocation.getLongitude();

        if (!isValidCoordinate(latitude, -90, 90)
                || !isValidCoordinate(longitude, -180, 180)) {
            return;
        }

        RideLocation point = new RideLocation();

        point.setRide(ride);
        point.setLatitude(latitude);
        point.setLongitude(longitude);
        point.setRecordedAt(LocalDateTime.now());

        rideLocationRepository.save(point);
    }

    // CALCULATE DISTANCE USING SUCCESSIVE GPS POINTS
    private double calculateTravelledDistance(
            List<RideLocation> points) {

        double totalDistance = 0.0;

        for (int i = 1; i < points.size(); i++) {

            RideLocation previous = points.get(i - 1);
            RideLocation current = points.get(i);

            double segmentDistance = calculateDistance(
                    previous.getLatitude(),
                    previous.getLongitude(),
                    current.getLatitude(),
                    current.getLongitude());

            if (segmentDistance >= GPS_NOISE_LIMIT_KM) {
                totalDistance += segmentDistance;
            }
        }

        return totalDistance;
    }

    // HAVERSINE DISTANCE
    private double calculateDistance(
            double lat1,
            double lon1,
            double lat2,
            double lon2) {

        double latitudeDifference =
                Math.toRadians(lat2 - lat1);

        double longitudeDifference =
                Math.toRadians(lon2 - lon1);

        double a =
                Math.sin(latitudeDifference / 2)
                * Math.sin(latitudeDifference / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(longitudeDifference / 2)
                * Math.sin(longitudeDifference / 2);

        double c = 2 * Math.atan2(
                Math.sqrt(a),
                Math.sqrt(1 - a));

        return EARTH_RADIUS_KM * c;
    }

    // VERIFY ASSIGNED CAPTAIN
    private void verifyAssignedCaptain(
            RideRequest ride,
            User captain) {

        if (ride.getAssignedCaptain() == null
                || !ride.getAssignedCaptain()
                        .getId().equals(captain.getId())) {
            throw new RuntimeException(
                    "You are not assigned to this ride");
        }
    }

    // GET APPROVED CAPTAIN
    private User getApprovedCaptain(String captainEmail) {

        if (captainEmail == null || captainEmail.isBlank()) {
            throw new RuntimeException(
                    "Captain authentication required");
        }

        User captain = userRepository
                .findByEmailIgnoreCase(captainEmail)
                .orElseThrow(() ->
                        new RuntimeException("Captain not found"));

        if (!"CAPTAIN".equalsIgnoreCase(captain.getRole())
                || !"APPROVED".equalsIgnoreCase(
                        captain.getVerificationStatus())) {
            throw new RuntimeException(
                    "Only approved captains can perform this action");
        }

        return captain;
    }

    // GET CUSTOMER RIDE HISTORY
    @Transactional(readOnly = true)
    public List<RideRequest> getCustomerRides(Long customerId) {

        if (!customerRepository.existsById(customerId)) {
            throw new RuntimeException("Customer not found");
        }

        return rideRequestRepository
                .findByCustomerIdOrderByCreatedAtDesc(customerId);
    }

    // VALIDATE GPS COORDINATES
    private boolean isValidCoordinate(
            Double value,
            double minimum,
            double maximum) {

        return value != null
                && Double.isFinite(value)
                && value >= minimum
                && value <= maximum;
    }

    private boolean isValidCoordinate(
            double value,
            double minimum,
            double maximum) {

        return Double.isFinite(value)
                && value >= minimum
                && value <= maximum;
    }
}
