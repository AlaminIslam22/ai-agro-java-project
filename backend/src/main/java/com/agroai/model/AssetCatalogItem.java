package com.agroai.model;

import java.time.Instant;
import java.util.List;

public class AssetCatalogItem {
    private String assetId;
    private String categoryId;
    private String categoryName;
    private String name;
    private String description;
    private String imageRef;
    private String icon;
    private String defaultUnit;
    private List<String> allowedUnits;
    private boolean active = true;
    private Instant createdAt;
    private Instant updatedAt;

    public AssetCatalogItem() {}

    public AssetCatalogItem(
            String assetId,
            String categoryId,
            String categoryName,
            String name,
            String description,
            String imageRef,
            String icon,
            String defaultUnit,
            List<String> allowedUnits,
            boolean active
    ) {
        this.assetId = assetId;
        this.categoryId = categoryId;
        this.categoryName = categoryName;
        this.name = name;
        this.description = description;
        this.imageRef = imageRef;
        this.icon = icon;
        this.defaultUnit = defaultUnit;
        this.allowedUnits = allowedUnits;
        this.active = active;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public String getAssetId() { return assetId; }
    public void setAssetId(String assetId) { this.assetId = assetId; }
    public String getCategoryId() { return categoryId; }
    public void setCategoryId(String categoryId) { this.categoryId = categoryId; }
    public String getCategoryName() { return categoryName; }
    public void setCategoryName(String categoryName) { this.categoryName = categoryName; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getImageRef() { return imageRef; }
    public void setImageRef(String imageRef) { this.imageRef = imageRef; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public String getDefaultUnit() { return defaultUnit; }
    public void setDefaultUnit(String defaultUnit) { this.defaultUnit = defaultUnit; }
    public List<String> getAllowedUnits() { return allowedUnits; }
    public void setAllowedUnits(List<String> allowedUnits) { this.allowedUnits = allowedUnits; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
