package com.nirvana.member.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "userProfiles")
public class UserProfile {
    private static final String WITHDRAWN_DISPLAY_NAME = "탈퇴한 회원";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "userUuid", nullable = false, updatable = false, length = 36)
    private String userUuid;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, length = 30)
    private String nickname;

    @Column(name = "countryCode", length = 2)
    private String countryCode;

    @Column(name = "deletedAt")
    private LocalDateTime deletedAt;

    protected UserProfile() {
    }

    public UserProfile(UUID userUuid, String name, String nickname, String countryCode) {
        this.userUuid = userUuid.toString();
        this.name = name;
        this.nickname = nickname;
        this.countryCode = countryCode;
    }

    /** 이름·닉네임·국가 코드를 바꾸고, 닉네임이 바뀌었으면 true를 돌려준다. */
    public boolean update(String name, String nickname, String countryCode) {
        boolean nicknameChanged = !this.nickname.equals(nickname);
        this.name = name;
        this.nickname = nickname;
        this.countryCode = countryCode;
        return nicknameChanged;
    }

    public String anonymize(LocalDateTime now) {
        name = WITHDRAWN_DISPLAY_NAME;
        nickname = WITHDRAWN_DISPLAY_NAME;
        countryCode = null;
        deletedAt = now;
        return nickname;
    }

    public UUID getUserUuid() {
        return UUID.fromString(userUuid);
    }

    public String getName() {
        return name;
    }

    public String getNickname() {
        return nickname;
    }

    public String getCountryCode() {
        return countryCode;
    }
}
