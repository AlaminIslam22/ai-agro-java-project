package com.agroai.model;

public class AssetCategory {
    private String categoryId;
    private String name;
    private String icon;
    private String description;
    private int sortOrder;

    public AssetCategory() {}

    public AssetCategory(String categoryId, String name, String icon, String description, int sortOrder) {
        this.categoryId = categoryId;
        this.name = name;
        this.icon = icon;
        this.description = description;
        this.sortOrder = sortOrder;
    }

    public String getCategoryId() { return categoryId; }
    public void setCategoryId(String categoryId) { this.categoryId = categoryId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}
