package io.tanio.common.admin;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.tanio.common.data.Settings;
import io.tanio.common.security.CurrentAccount;
import io.tanio.common.web.PageResponse;
import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "admin: this service")
@RestController
@RequestMapping("/api/v1/admin/${tanio.service}/settings")
@RequiredArgsConstructor
public class AdminSettingsController {

    private final AdminSettings adminSettings;
    private final Settings settings;

    @Operation(summary = "All switches with their values")
    @GetMapping
    PageResponse<SettingInfo> all() {
        return new PageResponse<>(adminSettings.all(), null);
    }

    @Operation(summary = "Change a switch. It works here at once and in the other instance after at most 60 seconds")
    @PutMapping("/{name}")
    SettingInfo change(@CurrentAccount Long adminId, @PathVariable("name") String name,
            @Valid @RequestBody ChangeSettingRequest request, HttpServletRequest http) {
        SettingInfo result = adminSettings.change(
                new AdminCall(adminId, http.getRemoteAddr(), request.getReason()), name, request.getValue());
        settings.readAgain();
        return result;
    }
}
