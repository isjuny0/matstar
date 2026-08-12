package com.matstar.feed.service;

import com.matstar.auth.profile.entity.ProfileEntity;
import com.matstar.feed.entity.FriendActivityEntity;
import com.matstar.feed.repository.FriendActivityRepository;
import com.matstar.rating.entity.RatingEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FriendActivityService {

    private final FriendActivityRepository friendActivityRepository;

    public void recordRatingCreated(RatingEntity rating) {
        friendActivityRepository.save(FriendActivityEntity.ratingCreated(rating));
    }

    public void recordFriendConnected(ProfileEntity actorProfile) {
        friendActivityRepository.save(FriendActivityEntity.friendConnected(actorProfile));
    }
}
