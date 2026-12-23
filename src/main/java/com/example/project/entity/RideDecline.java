
package com.example.project.entity;

import java.time.LocalDateTime;

import jakarta.persistence.*;

@Entity
@Table(
    name = "ride_declines",
    uniqueConstraints = {
        @UniqueConstraint(
            columnNames = {"ride_id", "captain_id"}
        )
    }
)
public class RideDecline {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ride_id", nullable = false)
    private RideRequest ride;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "captain_id", nullable = false)
    private User captain;

    @Column(nullable = false)
    private LocalDateTime declinedAt;

    @Column(length = 30)
    private String reason;

    public RideDecline() {
    }

    @PrePersist
    public void prePersist() {
        if (declinedAt == null) {
            declinedAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public RideRequest getRide() {
        return ride;
    }

    public void setRide(RideRequest ride) {
        this.ride = ride;
    }

    public User getCaptain() {
        return captain;
    }

    public void setCaptain(User captain) {
        this.captain = captain;
    }

    public LocalDateTime getDeclinedAt() {
        return declinedAt;
    }

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
