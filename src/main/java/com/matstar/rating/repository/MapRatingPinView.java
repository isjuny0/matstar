package com.matstar.rating.repository;

public interface MapRatingPinView {

    Long getRestaurantId();

    Double getLatitude();

    Double getLongitude();

    Double getAverageScore();
}
