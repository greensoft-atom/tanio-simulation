package io.tanio.player.profile.api;

import io.swagger.v3.oas.annotations.Operation;
import io.tanio.common.security.CurrentAccount;
import io.tanio.player.profile.application.Birthday;
import io.tanio.player.profile.application.NameInfo;
import io.tanio.player.profile.application.NameService;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
public class NameController {

    private final NameService names;

    @Operation(summary = "A new nickname: 2-16 letters, digits or _. The first change at once, then every 30 days")
    @PutMapping("/nickname")
    NameInfo nickname(@CurrentAccount Long accountId, @Valid @RequestBody NicknameRequest request) {
        return names.changeNickname(accountId, request.getNickname());
    }

    @Operation(summary = "The birthday, month and day. It can be set only once")
    @PutMapping("/birthday")
    Birthday birthday(@CurrentAccount Long accountId, @Valid @RequestBody BirthdayRequest request) {
        return names.setBirthday(accountId, request.getMonth(), request.getDay());
    }
}
