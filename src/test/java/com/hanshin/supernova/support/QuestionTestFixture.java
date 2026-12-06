package com.hanshin.supernova.support;

import com.hanshin.supernova.community.domain.CommCounter;
import com.hanshin.supernova.community.domain.Community;
import com.hanshin.supernova.community.infrastructure.CommunityRepository;
import com.hanshin.supernova.question.dto.request.QuestionRequest;
import com.hanshin.supernova.user.domain.Activity;
import com.hanshin.supernova.user.domain.Authority;
import com.hanshin.supernova.user.domain.User;
import com.hanshin.supernova.user.infrastructure.UserRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;

/**
 * 질문 등록 통합 테스트용 데이터 준비.
 * 사용자 id 마다 처리율 제한 버킷이 따로 생기므로 테스트마다 새 사용자를 만든다.
 */
@TestComponent
public class QuestionTestFixture {

    private final UserRepository userRepository;
    private final CommunityRepository communityRepository;

    public QuestionTestFixture(UserRepository userRepository,
            CommunityRepository communityRepository) {
        this.userRepository = userRepository;
        this.communityRepository = communityRepository;
    }

    public void ensureSystemUser() {
        if (userRepository.findByAuthority(Authority.SYSTEM).isEmpty()) {
            userRepository.save(user(Authority.SYSTEM));
        }
    }

    public User newUser() {
        return userRepository.save(user(Authority.USER));
    }

    public Community newCommunity(Long createdBy) {
        return communityRepository.save(Community.builder()
                .name("comm-" + UUID.randomUUID())
                .createdBy(createdBy)
                .isVisible(true)
                .isPublic(true)
                .commCounter(new CommCounter(0, 0))
                .build());
    }

    public static QuestionRequest aiRequestedQuestion(Long commId) {
        return QuestionRequest.builder()
                .title("광합성은 어떻게 일어나나요?")
                .content("엽록체에서 일어나는 과정을 알고 싶어요.")
                .commId(commId)
                .hashtags(List.of())
                .isAiAnswerRequested(true)
                .build();
    }

    private static User user(Authority authority) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return User.builder()
                .email(suffix + "@test.com")
                .password("pw")
                .username("user-" + suffix)
                .nickname("nick-" + suffix)
                .authority(authority)
                .activity(new Activity(false, false, false, false))
                .build();
    }
}
