package com.matstar.location.domain;

public enum LocationSearchType {
    ADMINISTRATIVE_AREA(LocationSearchGroup.REGION),
    ADDRESS(LocationSearchGroup.REGION),
    SUBWAY_STATION(LocationSearchGroup.STATION);

    private final LocationSearchGroup group;

    LocationSearchType(LocationSearchGroup group) {
        this.group = group;
    }

    public LocationSearchGroup getGroup() {
        return group;
    }
}
