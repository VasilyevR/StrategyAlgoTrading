package rv.trading.strategy.portal.web.admin;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import rv.trading.strategy.portal.dto.request.UserCreateRequest;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.UserManagementService;

@Controller
@RequestMapping("/admin/users")
public class AdminUserController {
    private final UserManagementService userManagementService;

    public AdminUserController(UserManagementService userManagementService) {
        this.userManagementService = userManagementService;
    }

    @PostMapping
    public String create(@Valid @ModelAttribute UserCreateRequest request) {
        userManagementService.createUser(request.login(), request.password(), request.role());
        return "redirect:/admin";
    }

    @PostMapping("/{id}/toggle-enabled")
    public String setEnabled(@PathVariable long id, @RequestParam boolean enabled,
                             @AuthenticationPrincipal PortalUserPrincipal actingAdmin) {
        userManagementService.setEnabled(id, enabled, actingAdmin.id());
        return "redirect:/admin";
    }
}
