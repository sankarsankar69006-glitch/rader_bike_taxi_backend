
package com.example.project.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.project.entity.CaptainLocation;
import com.example.project.entity.User;
import com.example.project.repository.CaptainLocationRepository;
import com.example.project.repository.UserRepository;

@Service
public class NearbyCaptainService {

    private static final Logger log =
            LoggerFactory.getLogger(NearbyCaptainService.class);

    private static final double SEARCH_RADIUS_KM = 3.0;
    private static final int GPS_FRESHNESS_MINUTES = 2;
    private static final double MAX_LIVE_GPS_ACCURACY = 150.0;

    private final CaptainLocationRepository locationRepository;
    private final UserRepository userRepository;

    public NearbyCaptainService(
            CaptainLocationRepository locationRepository,
            UserRepository userRepository) {

        this.locationRepository = locationRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<NearbyCaptainResponse> findNearbyCaptains(
            double pickupLatitude,
            double pickupLongitude) {

        return findNearbyCaptains(
                pickupLatitude,
                pickupLongitude,
                new HashSet<Long>());
    }

    @Transactional(readOnly = true)
    public List<NearbyCaptainResponse> findNearbyCaptains(
            double pickupLatitude,
            double pickupLongitude,
            Set<Long> excludedCaptainIds) {

        if (!isValidCoordinate(pickupLatitude, -90, 90)
                || !isValidCoordinate(pickupLongitude, -180, 180)) {

            throw new IllegalArgumentException(
                    "Invalid pickup coordinates");
        }

        Set<Long> excluded = excludedCaptainIds == null
                ? new HashSet<>()
                : excludedCaptainIds;

        List<User> approvedCaptains =
                userRepository.findByRoleAndVerificationStatus(
                        "CAPTAIN", "APPROVED");

        Map<Long, User> approvedCaptainMap = new HashMap<>();

        for (User user : approvedCaptains) {
            approvedCaptainMap.put(user.getId(), user);
        }

        List<CaptainLocation> activeLocations =
                locationRepository.findByOnDutyTrue();

        List<NearbyCaptainResponse> nearbyCaptains =
                new ArrayList<>();

        LocalDateTime freshnessLimit =
                LocalDateTime.now().minusMinutes(
                        GPS_FRESHNESS_MINUTES);

        int staleCount = 0;
        int invalidGpsCount = 0;
        int notApprovedCount = 0;
        int excludedCount = 0;
        int outsideRadiusCount = 0;

        log.info(
                "[RADER-DISPATCH-CHECK] Pickup: {}, {} | Approved captains: {} | ON DUTY locations: {}",
                pickupLatitude,
                pickupLongitude,
                approvedCaptains.size(),
                activeLocations.size());

        for (CaptainLocation location : activeLocations) {

            Long captainId = location.getUserId();

            // GPS must have a real and fresh update
            if (location.getUpdatedAt() == null
                    || location.getUpdatedAt().isBefore(freshnessLimit)) {

                staleCount++;

                log.info(
                        "[RADER-DISPATCH-CHECK] Captain {} skipped: GPS location is stale. UpdatedAt={}",
                        captainId,
                        location.getUpdatedAt());

                continue;
            }

            // Validate GPS accuracy
            if (!Double.isFinite(location.getAccuracy())
                    || location.getAccuracy() <= 0
                    || location.getAccuracy() > MAX_LIVE_GPS_ACCURACY) {

                invalidGpsCount++;

                log.info(
                        "[RADER-DISPATCH-CHECK] Captain {} skipped: Invalid or poor GPS accuracy. Accuracy={}m",
                        captainId,
                        location.getAccuracy());

                continue;
            }

            // Validate stored GPS coordinates
            if (!isValidCoordinate(location.getLatitude(), -90, 90)
                    || !isValidCoordinate(location.getLongitude(), -180, 180)) {

                invalidGpsCount++;

                log.info(
                        "[RADER-DISPATCH-CHECK] Captain {} skipped: Invalid GPS coordinates. Latitude={}, Longitude={}",
                        captainId,
                        location.getLatitude(),
                        location.getLongitude());

                continue;
            }

            User captain = approvedCaptainMap.get(captainId);

            if (captain == null) {

                notApprovedCount++;

                log.info(
                        "[RADER-DISPATCH-CHECK] Captain {} skipped: Captain is not APPROVED with role CAPTAIN",
                        captainId);

                continue;
            }

            if (excluded.contains(captain.getId())) {

                excludedCount++;

                log.info(
                        "[RADER-DISPATCH-CHECK] Captain {} skipped: Already excluded for this ride",
                        captain.getId());

                continue;
            }

            double distance = calculateDistance(
                    pickupLatitude,
                    pickupLongitude,
                    location.getLatitude(),
                    location.getLongitude());

            if (distance <= SEARCH_RADIUS_KM) {

                nearbyCaptains.add(
                        new NearbyCaptainResponse(
                                captain.getId(),
                                captain.getFullName(),
                                distance,
                                location.getLatitude(),
                                location.getLongitude()));

                log.info(
                        "[RADER-DISPATCH-CHECK] Captain {} is ELIGIBLE. Distance={} km | Accuracy={}m",
                        captain.getId(),
                        distance,
                        location.getAccuracy());

            } else {

                outsideRadiusCount++;

                log.info(
                        "[RADER-DISPATCH-CHECK] Captain {} skipped: Outside 3 KM radius. Distance={} km",
                        captain.getId(),
                        distance);
            }
        }

        nearbyCaptains.sort(
                (a, b) -> Double.compare(
                        a.getDistanceKm(),
                        b.getDistanceKm()));

        log.info(
                "[RADER-DISPATCH-CHECK] RESULT | Eligible: {} | Stale GPS: {} | Invalid GPS: {} | Not approved: {} | Excluded: {} | Outside radius: {}",
                nearbyCaptains.size(),
                staleCount,
                invalidGpsCount,
                notApprovedCount,
                excludedCount,
                outsideRadiusCount);

        return nearbyCaptains;
    }

    private double calculateDistance(
            double lat1,
            double lon1,
            double lat2,
            double lon2) {

        double earthRadius = 6371.0;

        double latDistance =
                Math.toRadians(lat2 - lat1);

        double lonDistance =
                Math.toRadians(lon2 - lon1);

        double a =
                Math.sin(latDistance / 2)
                * Math.sin(latDistance / 2)
                + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.sin(lonDistance / 2)
                * Math.sin(lonDistance / 2);

        double c = 2 * Math.atan2(
                Math.sqrt(a),
                Math.sqrt(1 - a));

        return earthRadius * c;
    }

    private boolean isValidCoordinate(
            double value,
            double min,
            double max) {

        return Double.isFinite(value)
                && value >= min
                && value <= max;
    }

    public static class NearbyCaptainResponse {

        private Long captainId;
        private String captainName;
        private double distanceKm;
        private double latitude;
        private double longitude;

        public NearbyCaptainResponse(
                Long captainId,
                String captainName,
                double distanceKm,
                double latitude,
                double longitude) {

            this.captainId = captainId;
            this.captainName = captainName;
            this.distanceKm = distanceKm;
            this.latitude = latitude;
            this.longitude = longitude;
        }

        public Long getCaptainId() {
            return captainId;
        }

        public String getCaptainName() {
            return captainName;
        }

        public double getDistanceKm() {
            return distanceKm;
        }

        public double getLatitude() {
            return latitude;
        }

        public double getLongitude() {
            return longitude;
        }
    }
}
