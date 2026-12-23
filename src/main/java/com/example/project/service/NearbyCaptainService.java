
package com.example.project.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.project.entity.CaptainLocation;
import com.example.project.entity.User;
import com.example.project.repository.CaptainLocationRepository;
import com.example.project.repository.UserRepository;

@Service
public class NearbyCaptainService {

    private static final double SEARCH_RADIUS_KM = 3.0;
    private static final int GPS_FRESHNESS_MINUTES = 2;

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

        for (CaptainLocation location : activeLocations) {

            if (location.getUpdatedAt() == null
                    || location.getUpdatedAt().isBefore(
                            freshnessLimit)) {
                continue;
            }

            User captain = approvedCaptainMap.get(
                    location.getUserId());

            if (captain == null) {
                continue;
            }

            // Do not send the same ride to declined/cancelled captains.
            if (excluded.contains(captain.getId())) {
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
            }
        }

        nearbyCaptains.sort(
                (a, b) -> Double.compare(
                        a.getDistanceKm(),
                        b.getDistanceKm()));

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
