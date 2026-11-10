package com.catalog.homepage;

import java.util.UUID;

import com.catalog.common.Ids;
import com.catalog.storage.Media;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "homepage_carousel_items")
public class HomepageCarouselItem {

    @Id
    private UUID id;

    @Column(name = "sort_order", nullable = false)
    private short sortOrder;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "media_id")
    private Media media;

    @Column(nullable = false)
    private String href;

    @PrePersist
    void prePersist() {
        if (id == null) {
            id = Ids.v7();
        }
    }

    public UUID getId() {
        return id;
    }

    public short getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(short sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Media getMedia() {
        return media;
    }

    public void setMedia(Media media) {
        this.media = media;
    }

    public String getHref() {
        return href;
    }

    public void setHref(String href) {
        this.href = href;
    }
}
