package com.carenest.backend.security;

import com.carenest.backend.exception.ForbiddenException;
import com.carenest.backend.repository.ElderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class UserDataAccess {
    private final ElderRepository elders;

    public void requireElderAccess(CustomUserDetails actor, String elderId) {
        boolean allowed = switch (actor.role()) {
            case FAMILY_MEMBER -> elders.existsByIdAndGuardianId(elderId, actor.id());
            case ELDER -> elderId.equals(actor.id());
            case STAFF -> elders.existsByIdAndAssignedStaff_Id(elderId, actor.id());
            case MANAGER -> elders.existsByIdAndManagedByManager_Id(elderId, actor.id())
                    || elders.existsById(elderId);
            default -> false;
        };
        if (!allowed) {
            throw new ForbiddenException();
        }
    }
}
