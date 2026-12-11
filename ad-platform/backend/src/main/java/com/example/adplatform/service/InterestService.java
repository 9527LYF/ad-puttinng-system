package com.example.adplatform.service;

import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.UserInterestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InterestService {
    private final UserInterestRepository repository;

    public InterestService(UserInterestRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void addTags(String platformUid, List<String> tags) {
        for (String tag : tags) {
            if (tag == null || tag.isBlank()) continue;
            UserInterest interest = repository.findByPlatformUidAndTag(platformUid, tag).orElse(null);
            if (interest == null) {
                interest = new UserInterest(platformUid, tag, 1.0);
            } else {
                interest.setWeight(interest.getWeight() + 1.0);
            }
            interest.setUpdatedAt(java.time.LocalDateTime.now());
            repository.save(interest);
        }
    }

    public List<UserInterest> topInterests(String platformUid) {
        return repository.findByPlatformUidOrderByWeightDesc(platformUid);
    }

    public List<UserInterest> allInterests(String platformUid) {
        return repository.findAllByPlatformUid(platformUid);
    }

    @Transactional
    public void setWeight(String platformUid, String tag, Double weight) {
        UserInterest interest = repository.findByPlatformUidAndTag(platformUid, tag).orElse(null);
        if (interest == null) {
            interest = new UserInterest(platformUid, tag, weight);
        } else {
            interest.setWeight(weight);
        }
        interest.setUpdatedAt(java.time.LocalDateTime.now());
        repository.save(interest);
    }
}
