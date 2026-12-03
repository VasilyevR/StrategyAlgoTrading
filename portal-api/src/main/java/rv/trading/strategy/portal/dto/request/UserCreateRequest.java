package rv.trading.strategy.portal.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import rv.trading.strategy.contracts.enums.PortalRole;

public record UserCreateRequest(
        @NotBlank @Size(max = 255) String login,
        @NotBlank String password,
        PortalRole role
) {
}
