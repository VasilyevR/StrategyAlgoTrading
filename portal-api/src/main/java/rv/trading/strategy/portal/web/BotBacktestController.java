package rv.trading.strategy.portal.web;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import rv.trading.strategy.portal.dto.backtest.BacktestErrorMessage;
import rv.trading.strategy.portal.dto.backtest.BacktestTickModeOption;
import rv.trading.strategy.portal.dto.backtest.BacktestViewFragment;
import rv.trading.strategy.portal.dto.backtest.BotBacktestContext;
import rv.trading.strategy.portal.dto.backtest.BotBacktestForm;
import rv.trading.strategy.portal.dto.backtest.BotBacktestResult;
import rv.trading.strategy.portal.security.PortalUserPrincipal;
import rv.trading.strategy.portal.service.BotBacktestService;

import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
public class BotBacktestController {

    private final BotBacktestService botBacktestService;

    @GetMapping("/bots/{id}/backtest")
    public String backtestPanel(@AuthenticationPrincipal PortalUserPrincipal principal,
                                @PathVariable long id,
                                Model model) {
        BotBacktestContext context = botBacktestService.loadContext(principal.id(), id);
        model.addAttribute("context", context);
        model.addAttribute("form", context.defaultForm());
        model.addAttribute("tickModeOptions", BacktestTickModeOption.values());
        return BacktestViewFragment.PANEL.viewName();
    }

    @PostMapping("/bots/{id}/backtest")
    public String runBacktest(@AuthenticationPrincipal PortalUserPrincipal principal,
                              @PathVariable long id,
                              @Valid @ModelAttribute("form") BotBacktestForm form,
                              BindingResult bindingResult,
                              Model model) {
        model.addAttribute("botId", id);
        if (bindingResult.hasErrors()) {
            String message = formatValidationErrors(bindingResult);
            model.addAttribute("result", new BotBacktestResult(null, message, null));
            return BacktestViewFragment.RESULT.viewName();
        }
        BotBacktestResult result = botBacktestService.runBacktest(principal.id(), id, form);
        model.addAttribute("result", result);
        return BacktestViewFragment.RESULT.viewName();
    }

    @GetMapping("/bots/{id}/backtest/jobs/{jobId}")
    public String pollBacktestJob(@AuthenticationPrincipal PortalUserPrincipal principal,
                                  @PathVariable long id,
                                  @PathVariable String jobId,
                                  Model model) {
        model.addAttribute("botId", id);
        BotBacktestResult result = botBacktestService.pollBacktestJob(principal.id(), id, jobId);
        model.addAttribute("result", result);
        return BacktestViewFragment.RESULT.viewName();
    }

    private String formatValidationErrors(BindingResult bindingResult) {
        String details = bindingResult.getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        if (details.isBlank()) {
            return BacktestErrorMessage.VALIDATION_FALLBACK.text();
        }
        return "Invalid parameters: " + details;
    }
}
