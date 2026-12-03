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

    @Column(name = "hero_kicker", nullable = false)
    private String heroKicker = "";

    @Column(name = "hero_title", nullable = false)
    private String heroTitle = "";

    @Column(name = "hero_cta_label", nullable = false)
    private String heroCtaLabel = "";

    @Column(name = "hero_cta_href", nullable = false)
    private String heroCtaHref = "/catalog";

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

    public String getHeroKicker() {
        return heroKicker;
    }

    public void setHeroKicker(String heroKicker) {
        this.heroKicker = heroKicker;
    }

    public String getHeroTitle() {
        return heroTitle;
    }

    public void setHeroTitle(String heroTitle) {
        this.heroTitle = heroTitle;
    }

    public String getHeroCtaLabel() {
        return heroCtaLabel;
    }

    public void setHeroCtaLabel(String heroCtaLabel) {
        this.heroCtaLabel = heroCtaLabel;
    }

    public String getHeroCtaHref() {
        return heroCtaHref;
    }

    public void setHeroCtaHref(String heroCtaHref) {
        this.heroCtaHref = heroCtaHref;
    }

    public int getVersion() {
        return version;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
