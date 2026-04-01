package com.hrms.modules.user.service;

import com.hrms.master.entity.UserEntity;

public record ProvisionedUser(
        UserEntity user,
        String rawPassword
) {
}
