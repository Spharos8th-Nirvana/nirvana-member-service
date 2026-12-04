package com.nirvana.member.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * DATETIME 기록에 쓰는 UTC Clock (팀 컨벤션 04·08, 2026-11-30 확정: DATETIME은 UTC로 저장).
 * 테스트에서 시각을 고정할 수 있도록 주입해서 쓴다.
 */
@Configuration(proxyBeanMethods = false)
public class TimeConfig {
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
