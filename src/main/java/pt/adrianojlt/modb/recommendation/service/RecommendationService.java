package pt.adrianojlt.modb.recommendation.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;

import pt.adrianojlt.modb.admin.dto.PagedResponse;
import pt.adrianojlt.modb.auth.entity.User;
import pt.adrianojlt.modb.auth.repository.UserRepository;
import pt.adrianojlt.modb.common.exception.RecommendationNotFoundException;
import pt.adrianojlt.modb.common.exception.UserNotFoundException;
import pt.adrianojlt.modb.recommendation.dto.AdminRecommendationItem;
import pt.adrianojlt.modb.recommendation.dto.RecommendationItem;
import pt.adrianojlt.modb.recommendation.dto.RecommendationRequest;
import pt.adrianojlt.modb.recommendation.dto.RecommendationsResponse;
import pt.adrianojlt.modb.recommendation.dto.TitleProgress;
import pt.adrianojlt.modb.recommendation.entity.Recommendation;
import pt.adrianojlt.modb.recommendation.repository.RecommendationRepository;
import pt.adrianojlt.modb.sync.entity.SyncSection;
import pt.adrianojlt.modb.sync.service.SyncService;

@Service
public class RecommendationService {

    private static final int MAX_PAGE_SIZE = 200;
    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);

    private final Clock clock;
    private final SyncService syncService;
    private final UserRepository userRepository;
    private final RecommendationRepository recommendationRepository;

    public RecommendationService(
            Clock clock,
            SyncService syncService,
            UserRepository userRepository,
            RecommendationRepository recommendationRepository) {
        this.clock = clock;
        this.syncService = syncService;
        this.userRepository = userRepository;
        this.recommendationRepository = recommendationRepository;
    }

    @Transactional(readOnly = true)
    public RecommendationsResponse getActiveRecommendations(Long userId) {
        List<RecommendationItem> items = recommendationRepository
                .findByUserIdAndDismissedAtIsNullOrderByRecommendedAtDescIdDesc(userId)
                .stream()
                .map(RecommendationItem::from)
                .toList();

        return new RecommendationsResponse(items);
    }

    @Transactional
    public void dismiss(Long userId, String titleId) {
        int dismissed = recommendationRepository.dismiss(userId, titleId, clock.instant());

        if (dismissed > 0) {
            log.info("recommendation_dismissed user_id={} title_id={}", userId, titleId);
        }
    }

    @Transactional
    public void recommend(Long senderId, RecommendationRequest request) {
        Set<Long> userIds = request.userIds();
        Map<Long, User> users = lockUsers(senderId, userIds);

        if (!users.keySet().containsAll(userIds)) {
            throw new UserNotFoundException();
        }

        Instant now = clock.instant();
        List<Recommendation> sent = new ArrayList<>();
        Map<Long, Recommendation> existing = recommendationRepository
                .findByTitleIdAndUserIdIn(request.id(), userIds)
                .stream()
                .collect(Collectors.toMap(stored -> stored.getUser().getId(), Function.identity()));

        for (Long userId : userIds) {
            TitleProgress progress = findWatchActivity(userId).progressOf(request.id(), request.type());
            Recommendation recommendation = existing.getOrDefault(
                    userId,
                    new Recommendation(users.get(userId), request.id()));

            recommendation.send(
                    request,
                    users.get(senderId),
                    progress.status(),
                    now);
            sent.add(recommendation);
        }

        recommendationRepository.saveAll(sent);
        log.info("recommendation_sent sender_id={} title_id={} user_ids={}", senderId, request.id(), userIds);
    }

    @Transactional(readOnly = true)
    public PagedResponse<AdminRecommendationItem> getRecommendations(int page, int size) {
        int clampedPage = Math.max(page, 0);
        int clampedSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Map<Long, WatchActivity> activityByUserId = new HashMap<>();
        List<AdminRecommendationItem> items = new ArrayList<>();

        Page<Recommendation> recommendationPage = recommendationRepository
                .findAllByOrderByRecommendedAtDescIdDesc(PageRequest.of(clampedPage, clampedSize));

        for (Recommendation recommendation : recommendationPage) {
            WatchActivity activity = activityByUserId.computeIfAbsent(
                    recommendation.getUser().getId(),
                    this::findWatchActivity);
            TitleProgress progress = activity.progressOf(recommendation.getTitleId(), recommendation.getType());

            items.add(AdminRecommendationItem.from(recommendation, progress));
        }

        return PagedResponse.from(recommendationPage, items);
    }

    @Transactional
    public void delete(Long recommendationId) {
        if (recommendationRepository.deleteByRecommendationId(recommendationId) == 0) {
            throw new RecommendationNotFoundException();
        }

        log.info("recommendation_deleted recommendation_id={}", recommendationId);
    }

    /**
     * The locks make two requests for the same user and title wait for each other, as the row may not exist yet. The
     * sender is locked with the others, in one order, because storing a recommendation also locks its sender.
     */
    private Map<Long, User> lockUsers(Long senderId, Set<Long> userIds) {
        Set<Long> lockedIds = new HashSet<>(userIds);
        lockedIds.add(senderId);

        return userRepository.findAllForUpdateByIdIn(lockedIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private WatchActivity findWatchActivity(Long userId) {
        return new WatchActivity(
                findSection(userId, SyncSection.PROGRESS),
                findSection(userId, SyncSection.WATCHED));
    }

    private JsonNode findSection(Long userId, SyncSection section) {
        return syncService.findPayload(userId, section)
                .orElseGet(MissingNode::getInstance);
    }
}
