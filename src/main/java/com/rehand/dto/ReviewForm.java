package com.rehand.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.rehand.domain.Review;

/** "Leave a review" on a completed order: 1 to 5 stars (radio buttons) and an optional comment. */
public class ReviewForm {

    @NotNull(message = "Choose a rating from 1 to 5 stars.")
    @Min(value = Review.RATING_MIN, message = "Choose a rating from 1 to 5 stars.")
    @Max(value = Review.RATING_MAX, message = "Choose a rating from 1 to 5 stars.")
    private Integer rating;

    @Size(max = Review.COMMENT_MAX, message = "The comment can have at most 500 characters.")
    private String comment;

    public Integer getRating() {
        return rating;
    }

    public void setRating(Integer rating) {
        this.rating = rating;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = FormText.trimToNull(comment == null ? null : comment.replace("\r\n", "\n"));
    }
}
