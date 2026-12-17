package com.carenest.backend.entity;

import com.carenest.backend.enums.UserRole;
import java.io.Serializable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class AuthTokenRevocationId implements Serializable {
    private String accountId;
    private UserRole accountRole;
}
