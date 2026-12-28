package com.nguyendat.shopee_be.controllers;

import com.nguyendat.shopee_be.dto.ProfileRequest;
import com.nguyendat.shopee_be.dto.UserDetailsDto;
import com.nguyendat.shopee_be.dto.UserDto;
import com.nguyendat.shopee_be.entities.User;
import com.nguyendat.shopee_be.services.UserService;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/user")
public class UserDetailController {

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private UserService userService;

    @PutMapping("/profile")
    public UserDto updateProfile(Principal principal, @Valid @RequestBody ProfileRequest request) {
        return userService.updateProfile(principal.getName(), request);
    }

    @GetMapping("/profile")
    public ResponseEntity<UserDetailsDto> getUserProfile(Principal principal){
        User user = (User) userDetailsService.loadUserByUsername(principal.getName());

        if(null == user){
            return new ResponseEntity<>(HttpStatus.UNAUTHORIZED);
        }

        UserDetailsDto userDetailsDto = UserDetailsDto.builder()
                .firstName(user.getFirstName())
                .lastName(user.getLastName())
                .email(user.getEmail())
                .avatar(user.getAvatar())
                .id(user.getId())
                .phoneNumber(user.getPhoneNumber())
                .role(user.getPrimaryRole())
                .addressList(user.getAddressList())
                .authorityList(user.getRoles()).build();

        return new ResponseEntity<>(userDetailsDto, HttpStatus.OK);

    }
}
