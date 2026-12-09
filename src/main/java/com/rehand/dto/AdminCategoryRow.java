package com.rehand.dto;

/** One category in the admin tree table, with its depth (0 = top level) and what blocks a delete. */
public class AdminCategoryRow {

    private final Long id;
    private final String name;
    private final String slug;
    private final int sortOrder;
    private final int depth;
    private final Long parentId;
    private final long listingCount;
    private final int childCount;

    public AdminCategoryRow(Long id, String name, String slug, int sortOrder, int depth, Long parentId,
                            long listingCount, int childCount) {
        this.id = id;
        this.name = name;
        this.slug = slug;
        this.sortOrder = sortOrder;
        this.depth = depth;
        this.parentId = parentId;
        this.listingCount = listingCount;
        this.childCount = childCount;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public int getDepth() {
        return depth;
    }

    public Long getParentId() {
        return parentId;
    }

    public long getListingCount() {
        return listingCount;
    }

    public int getChildCount() {
        return childCount;
    }

    /** A category can be deleted only when it has no listings (any status) and no subcategories. */
    public boolean isDeletable() {
        return listingCount == 0 && childCount == 0;
    }

    /** Subcategories may be added below levels 1 and 2 only (the tree has at most three levels). */
    public boolean isCanHaveChildren() {
        return depth < 2;
    }

    /** Name indented with non-breaking spaces and a marker, for the parent select. */
    public String getIndentedName() {
        return "    ".repeat(depth) + (depth > 0 ? "- " : "") + name;
    }
}
