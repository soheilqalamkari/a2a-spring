package io.a2aspring.web;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "application_owned_entity")
public class ApplicationOwnedEntity {
    @Id
    private Long id;

    @Column(nullable = false)
    private String payload;

    protected ApplicationOwnedEntity() { }

    public Long getId() { return id; }
    public String getPayload() { return payload; }
}
