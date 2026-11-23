package com.catalog.homepage;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "homepage_settings")
public class HomepageSettings {

    @Id
    private Boolean id = Boolean.TRUE;

    @Column(name = "selections_description", nullable = false)
    private String selectionsDescription = "";

    @Version
    private int version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @PreUpdate
    void preUpdate() {
        updatedAt = Instant.now();
    }

    public Boolean getId() {
        return id;
    }

    public String getSelectionsDescription() {
        return selectionsDescription;
    }

    public void setSelectionsDescription(String selectionsDescription) {
        this.selectionsDescription = selectionsDescription;
    }

    public int getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
