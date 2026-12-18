package com.springx.authdemo.auth.security;

import java.util.List;

import com.springx.authdemo.user.entity.User;
import com.springx.authdemo.user.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AuthLabUserDetailsService implements UserDetailsService {

    private final UserRepository users;

    public AuthLabUserDetailsService(UserRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        User user = users.findByLoginEmail(email)
                .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
        return new LoginUser(user);
    }

    public static final class LoginUser extends org.springframework.security.core.userdetails.User {

        private final long passwordVersion;

        LoginUser(User user) {
            super(user.getId().toString(), user.getPasswordHash(), user.isEnabled(), true, true, true, List.of());
            passwordVersion = user.getPasswordVersion();
        }

        public long getPasswordVersion() {
            return passwordVersion;
        }
    }
}
