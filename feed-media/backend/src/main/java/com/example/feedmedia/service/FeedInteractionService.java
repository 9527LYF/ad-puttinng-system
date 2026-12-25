package com.example.feedmedia.service;

import com.example.feedmedia.entity.Content;
import com.example.feedmedia.entity.ContentLike;
import com.example.feedmedia.entity.ContentShare;
import com.example.feedmedia.entity.FeedComment;
import com.example.feedmedia.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 信息流真实互动：点赞、转发、评论。
 * 计数保存在 content.likes / shares / comments 中并原子增减；明细表按 (contentId, uid) 去重。
 */
@Service
public class FeedInteractionService {
    private final ContentRepository contentRepository;
    private final ContentLikeRepository likeRepository;
    private final ContentShareRepository shareRepository;
    private final FeedCommentRepository commentRepository;

    public FeedInteractionService(ContentRepository contentRepository, ContentLikeRepository likeRepository,
                                  ContentShareRepository shareRepository, FeedCommentRepository commentRepository) {
        this.contentRepository = contentRepository;
        this.likeRepository = likeRepository;
        this.shareRepository = shareRepository;
        this.commentRepository = commentRepository;
    }

    @Transactional
    public Map<String, Object> toggleLike(Long contentId, String uid) {
        lockContent(contentId);
        boolean liked;
        if (likeRepository.deleteByContentIdAndUid(contentId, uid) == 0) {
            likeRepository.saveAndFlush(new ContentLike(contentId, uid));
            contentRepository.incrementLikes(contentId);
            liked = true;
        } else {
            contentRepository.decrementLikes(contentId);
            liked = false;
        }
        Content c = requireContent(contentId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("liked", liked);
        out.put("likes", c.getLikes() == null ? 0 : c.getLikes());
        return out;
    }

    @Transactional
    public Map<String, Object> toggleShare(Long contentId, String uid) {
        lockContent(contentId);
        boolean shared;
        if (shareRepository.deleteByContentIdAndUid(contentId, uid) == 0) {
            shareRepository.saveAndFlush(new ContentShare(contentId, uid));
            contentRepository.incrementShares(contentId);
            shared = true;
        } else {
            contentRepository.decrementShares(contentId);
            shared = false;
        }
        Content c = requireContent(contentId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("shared", shared);
        out.put("shares", c.getShares() == null ? 0 : c.getShares());
        return out;
    }

    @Transactional
    public Map<String, Object> addComment(Long contentId, String uid, String username, String body) {
        lockContent(contentId);
        String text = body == null ? "" : body.trim();
        if (text.isEmpty()) throw new IllegalArgumentException("评论内容不能为空");
        if (text.length() > 500) throw new IllegalArgumentException("评论不能超过 500 字");
        String name = (username == null || username.isBlank()) ? "微光用户" : username.trim();
        if (name.length() > 40) name = name.substring(0, 40);
        FeedComment saved = commentRepository.saveAndFlush(new FeedComment(contentId, uid, name, text));
        // 评论数始终等于真实评论明细条数，避免“按钮数”和弹窗列表不一致
        int count = Math.toIntExact(commentRepository.countByContentId(contentId));
        contentRepository.setComments(contentId, count);
        Content c = requireContent(contentId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("comment", saved);
        out.put("comments", c.getComments() == null ? 0 : c.getComments());
        return out;
    }

    @Transactional(readOnly = true)
    public List<FeedComment> comments(Long contentId) {
        requireContent(contentId);
        return commentRepository.findByContentIdOrderByIdAsc(contentId);
    }

    /** 某用户是否点过赞 / 转发过（供列表展示状态） */
    @Transactional(readOnly = true)
    public boolean liked(Long contentId, String uid) {
        return uid != null && !uid.isBlank() && likeRepository.existsByContentIdAndUid(contentId, uid);
    }

    @Transactional(readOnly = true)
    public boolean shared(Long contentId, String uid) {
        return uid != null && !uid.isBlank() && shareRepository.existsByContentIdAndUid(contentId, uid);
    }

    private void lockContent(Long contentId) {
        contentRepository.findByIdForUpdate(contentId)
            .orElseThrow(() -> new IllegalArgumentException("动态不存在: " + contentId));
    }

    private Content requireContent(Long contentId) {
        return contentRepository.findById(contentId)
            .orElseThrow(() -> new IllegalArgumentException("动态不存在: " + contentId));
    }
}
