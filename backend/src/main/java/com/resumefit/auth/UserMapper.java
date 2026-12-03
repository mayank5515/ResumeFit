package com.resumefit.auth;

import org.mapstruct.Mapper;

@Mapper
public interface UserMapper {

    AuthDtos.UserDto toDto(User user);
}
