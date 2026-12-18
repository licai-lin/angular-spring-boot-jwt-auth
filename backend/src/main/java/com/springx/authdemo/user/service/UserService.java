package com.springx.authdemo.user.service;

import java.time.Clock;
import java.time.ZoneId;
import java.util.Set;

import com.springx.authdemo.common.exception.InvalidFieldException;
import com.springx.authdemo.user.dto.UpdateProfileRequest;
import com.springx.authdemo.user.dto.UserProfileResponse;
import com.springx.authdemo.user.entity.User;
import com.springx.authdemo.user.repository.UserRepository;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads and updates the signed-in user's profile. The controller gets the user ID
 * from the verified access token, so callers cannot choose someone else's account
 * by sending a different ID in the request body.
 */
@Service
public class UserService {

    // Load Java's time zone IDs once so each request can reuse the same list.
    private static final Set<String> TIMEZONES = ZoneId.getAvailableZoneIds();

    private final UserRepository users;
    private final Clock clock;

    // Spring supplies the repository and clock. Tests can use a fixed clock
    // to check the exact time recorded for a profile change.
    public UserService(UserRepository users, Clock clock) {
        this.users = users;
        this.clock = clock;
    }

    /**
     * Registration and profile edits share these rules. A user can leave the
     * display name unset (null), but spaces alone would look like an empty name.
     * Every account needs a time zone such as Asia/Singapore so the app can
     * tell which local day a record belongs to, especially around midnight.
     */
    public static void validateProfile(String displayName, String timezone) {
        if (displayName != null && displayName.isBlank()) {
            throw new InvalidFieldException("displayName", "Must not be blank.");
        }
        if (timezone == null || !TIMEZONES.contains(timezone)) {
            throw new InvalidFieldException("timezone", "Must be a valid IANA timezone.");
        }
    }

    // GET /api/v1/users/me only reads data, so Spring can skip checking for changes.
    @Transactional(readOnly = true)
    public UserProfileResponse profile(Long id) {
        // The account may have been disabled or deleted since the token was checked.
        // Give the same error in both cases to keep the account status private.
        User user = users.findById(id).filter(User::isEnabled)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        
        // Only copy profile fields into the response. The User also holds the password hash.
        return UserProfileResponse.from(user);
    }

    /**
     * PATCH /api/v1/users/me changes only the fields the user sends.
     * One transaction keeps the row locked until the changes are saved or rolled back.
     */
    @Transactional
    public UserProfileResponse update(Long id, UpdateProfileRequest request) {
        // An empty request would change the update time without editing any profile field.
        if (!request.hasDisplayName() && !request.hasTimezone()) {
            throw new InvalidFieldException("body", "Supply displayName or timezone.");
        }
        // If a phone changes the name while a laptop changes the time zone,
        // the second edit waits and reads the first edit's saved values.
        // This prevents it from accidentally restoring an old value.
        User user = users.lockById(id).filter(User::isEnabled)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
                
        // {"timezone":"Asia/Singapore"} keeps the current name. {"displayName":null} clears it.
        // The getter returns null in both cases, so we check whether the field was sent.
        String displayName = request.hasDisplayName() ? request.getDisplayName() : user.getDisplayName();
        String timezone = request.hasTimezone() ? request.getTimezone() : user.getTimezone();
       
        // Check the complete profile before changing anything. A null time zone fails here.
        validateProfile(displayName, timezone);

        // JPA tracks this User and writes its changes when the transaction commits,
        // so there is no need to call users.save() again.
        user.updateProfile(displayName, timezone, clock.instant());
        return UserProfileResponse.from(user);
    }
}
