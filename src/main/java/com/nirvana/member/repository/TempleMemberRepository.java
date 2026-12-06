package com.nirvana.member.repository;

import com.nirvana.member.domain.TempleMember;
import com.nirvana.member.domain.TempleRole;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TempleMemberRepository extends JpaRepository<TempleMember, Long> {
    Optional<TempleMember> findByOperatorUuid(String operatorUuid);

    boolean existsByTempleUuidAndRole(String templeUuid, TempleRole role);
}
