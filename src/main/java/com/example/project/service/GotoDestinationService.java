
package com.example.project.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.project.entity.GotoDestination;
import com.example.project.entity.User;
import com.example.project.repository.GotoDestinationRepository;
import com.example.project.repository.UserRepository;

@Service
public class GotoDestinationService {

    private static final int MAX_ACTIVE_DESTINATIONS = 3;

    private final GotoDestinationRepository destinationRepository;
    private final UserRepository userRepository;

    public GotoDestinationService(
            GotoDestinationRepository destinationRepository,
            UserRepository userRepository) {
        this.destinationRepository = destinationRepository;
        this.userRepository = userRepository;
    }

    private User getCaptain(String email) {

        User captain = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() ->
                        new RuntimeException("Captain account not found"));

        if (!"CAPTAIN".equalsIgnoreCase(captain.getRole())) {
            throw new RuntimeException("Only captains can use GOTO");
        }

        return captain;
    }

    public List<GotoDestination> getDestinations(String email) {

        User captain = getCaptain(email);

        return destinationRepository
                .findByCaptain_IdOrderByCreatedAtDesc(captain.getId());
    }

    @Transactional
    public GotoDestination addDestination(
            String email,
            String destinationName,
            String address,
            Double latitude,
            Double longitude) {

        User captain = getCaptain(email);

        validateDestination(
                destinationName, address, latitude, longitude);

        GotoDestination destination = new GotoDestination();

        destination.setCaptain(captain);
        destination.setDestinationName(destinationName.trim());
        destination.setAddress(address.trim());
        destination.setLatitude(latitude);
        destination.setLongitude(longitude);
        destination.setActive(false);

        return destinationRepository.save(destination);
    }

    @Transactional
    public GotoDestination updateDestination(
            String email,
            Long destinationId,
            String destinationName,
            String address,
            Double latitude,
            Double longitude) {

        User captain = getCaptain(email);

        validateDestination(
                destinationName, address, latitude, longitude);

        GotoDestination destination = destinationRepository
                .findByIdAndCaptain_Id(destinationId, captain.getId())
                .orElseThrow(() ->
                        new RuntimeException("Destination not found"));

        destination.setDestinationName(destinationName.trim());
        destination.setAddress(address.trim());
        destination.setLatitude(latitude);
        destination.setLongitude(longitude);

        return destinationRepository.save(destination);
    }

    // Activate one destination without deactivating other destinations.
    // Maximum 3 destinations can be active at the same time.
    @Transactional
    public GotoDestination activateDestination(
            String email,
            Long destinationId) {

        User captain = getCaptain(email);

        GotoDestination selected = destinationRepository
                .findByIdAndCaptain_Id(destinationId, captain.getId())
                .orElseThrow(() ->
                        new RuntimeException("Destination not found"));

        if (Boolean.TRUE.equals(selected.isActive())) {
            return selected;
        }

        List<GotoDestination> destinations =
                destinationRepository
                .findByCaptain_IdOrderByCreatedAtDesc(captain.getId());

        long activeCount = destinations.stream()
                .filter(destination ->
                        Boolean.TRUE.equals(destination.isActive()))
                .count();

        if (activeCount >= MAX_ACTIVE_DESTINATIONS) {
            throw new IllegalStateException(
                    "You can activate a maximum of 3 GOTO areas. "
                    + "Turn OFF an existing area first.");
        }

        selected.setActive(true);

        return destinationRepository.save(selected);
    }

    // Deactivate only the selected destination.
    @Transactional
    public void deactivateDestination(
            String email,
            Long destinationId) {

        User captain = getCaptain(email);

        GotoDestination destination = destinationRepository
                .findByIdAndCaptain_Id(destinationId, captain.getId())
                .orElseThrow(() ->
                        new RuntimeException("Destination not found"));

        destination.setActive(false);

        destinationRepository.save(destination);
    }

    // Retained for compatibility with the existing global OFF endpoint.
    @Transactional
    public void deactivateDestination(String email) {

        User captain = getCaptain(email);

        List<GotoDestination> destinations =
                destinationRepository
                .findByCaptain_IdOrderByCreatedAtDesc(captain.getId());

        for (GotoDestination destination : destinations) {
            destination.setActive(false);
        }

        destinationRepository.saveAll(destinations);
    }

    @Transactional
    public void deleteDestination(String email, Long destinationId) {

        User captain = getCaptain(email);

        GotoDestination destination = destinationRepository
                .findByIdAndCaptain_Id(destinationId, captain.getId())
                .orElseThrow(() ->
                        new RuntimeException("Destination not found"));

        destinationRepository.delete(destination);
    }

    private void validateDestination(
            String name,
            String address,
            Double latitude,
            Double longitude) {

        if (name == null || name.isBlank()
                || address == null || address.isBlank()) {
            throw new IllegalArgumentException(
                    "Destination name and address are required");
        }

        if (latitude == null || longitude == null
                || !Double.isFinite(latitude)
                || !Double.isFinite(longitude)
                || latitude < -90 || latitude > 90
                || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException(
                    "Invalid destination coordinates");
        }
    }
}
