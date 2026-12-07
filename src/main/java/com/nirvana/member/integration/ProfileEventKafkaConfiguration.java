package com.nirvana.member.integration;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Slf4j
@Configuration(proxyBeanMethods = false)
class ProfileEventKafkaConfiguration {
    @Bean
    DefaultErrorHandler profileEventErrorHandler() {
        var handler = new DefaultErrorHandler(
                (record, exception) -> log.warn("Discarding invalid Kafka event. topic={} partition={} offset={}",
                        record.topic(), record.partition(), record.offset()),
                new FixedBackOff(5_000, FixedBackOff.UNLIMITED_ATTEMPTS));
        // 컨테이너 공통 오류 처리기라 모든 리스너의 형식 오류를 재시도하지 않도록 함께 등록한다.
        handler.addNotRetryableExceptions(ProfileCreationListener.InvalidProfileCreationEvent.class,
                TempleEventListener.InvalidTempleEvent.class);
        return handler;
    }
}
