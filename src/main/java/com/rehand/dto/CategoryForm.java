package com.rehand.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Admin form to create or edit a category: name, optional slug (made from the name when blank),
 * optional parent (none means a top-level category) and the sort order inside its parent.
 */
public class CategoryForm {

    public static final int NAME_MAX = 80;
    public static final int SLUG_MAX = 90;
    public static final int SORT_MAX = 9999;

    @NotBlank(message = "Enter a name.")
    @Size(max = NAME_MAX, message = "The name can have at most 80 characters.")
    private String name;

    @Size(max = SLUG_MAX, message = "The slug can have at most 90 characters.")
    @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$",
            message = "Use lower-case letters, digits and single hyphens, for example winter-coats.")
    private String slug;

    private Long parentId;

    @NotNull(message = "Enter a sort order.")
    @Min(value = 0, message = "The sort order must be 0 or more.")
    @Max(value = SORT_MAX, message = "The sort order can be at most 9999.")
    private Integer sortOrder = 0;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = FormText.trimToNull(name);
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = FormText.trimToNull(slug);
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
