package com.example.tenantdemo.dto;

import lombok.*;

/**
 * Data object populated from the JWT and attached to each request
 * as a request attribute named "userDO".
 *
 * Controllers receive it via:
 *   @RequestAttribute("userDO") UserDO userDO
 */
@Getter
@Setter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class UserDO {
    private Long userId;
    private String email;
    private String userType;
    private String tenantCode;   // which tenant this user belongs to
}
