package com.campustrade.vo;

import java.time.LocalDateTime;

public record PublicProfile(Long id, String nickname, String avatar, LocalDateTime createTime, boolean campusVerified) {
    public PublicProfile {
        if (nickname == null || nickname.isBlank()) nickname = "校友" + id;
    }
}
