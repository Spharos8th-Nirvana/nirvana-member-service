package com.nirvana.member.dto.response;

import com.nirvana.member.dto.result.StaffResult;
import java.util.List;
import org.springframework.data.domain.Page;

public record StaffPageResponse(List<StaffResult> items, int page, int size, long totalElements) {
    public static StaffPageResponse from(Page<StaffResult> page) {
        return new StaffPageResponse(page.getContent(), page.getNumber(), page.getSize(), page.getTotalElements());
    }
}
