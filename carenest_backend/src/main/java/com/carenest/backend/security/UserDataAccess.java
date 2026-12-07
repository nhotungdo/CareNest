package com.carenest.backend.security;

import com.carenest.backend.enums.FamilyLinkStatus;
import com.carenest.backend.enums.UserRole;
import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.FamilyLinkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserDataAccess {
    private final FamilyLinkRepository familyLinks;

    public Long readableUserId(CustomUserDetails actor, Long requestedUserId) {
        if (requestedUserId == null || actor.id().equals(requestedUserId)) {
            return actor.id();
        }
        if (actor.role() == UserRole.relative
                && familyLinks.existsByElderlyUser_IdAndElderlyUser_RoleAndRelativeUser_IdAndStatus(
                        requestedUserId, UserRole.elderly, actor.id(), FamilyLinkStatus.active)) {
            return requestedUserId;
        }
        throw new ForbiddenException();
    }
}
