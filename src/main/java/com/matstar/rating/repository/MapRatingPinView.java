package com.matstar.rating.repository;

public interface MapRatingPinView {

    Long getRestaurantId();

    String getName();

    String getCategory();

    Double getLatitude();

    Double getLongitude();

    Long getVisibleRatingCount();

    Long getMyRatingCount();

    Double getAverageScore();
}
