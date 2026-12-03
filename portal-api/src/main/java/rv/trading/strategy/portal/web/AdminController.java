package rv.trading.strategy.portal.web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import rv.trading.strategy.contracts.enums.BrokerCode;
import rv.trading.strategy.contracts.enums.IndicatorCode;
import rv.trading.strategy.contracts.enums.IndicatorParameterDataType;
import rv.trading.strategy.contracts.enums.InstrumentAssetType;
import rv.trading.strategy.contracts.enums.InstrumentMarketType;
import rv.trading.strategy.contracts.enums.PortalRole;
import rv.trading.strategy.contracts.enums.TimeframeCode;
import rv.trading.strategy.portal.service.BrokerService;
import rv.trading.strategy.portal.service.IndicatorParameterService;
import rv.trading.strategy.portal.service.IndicatorService;
import rv.trading.strategy.portal.service.InstrumentService;
import rv.trading.strategy.portal.service.InstrumentPairService;
import rv.trading.strategy.portal.service.TimeframeService;
import rv.trading.strategy.portal.service.UserManagementService;

@Controller
@RequestMapping("/admin")
public class AdminController {
    private final BrokerService brokerService;

    private final InstrumentService instrumentService;

    private final InstrumentPairService instrumentPairService;

    private final TimeframeService timeframeService;

    private final IndicatorService indicatorService;

    private final IndicatorParameterService indicatorParameterService;

    private final UserManagementService userManagementService;

    public AdminController(BrokerService brokerService, InstrumentService instrumentService,
                           InstrumentPairService instrumentPairService, TimeframeService timeframeService,
                           IndicatorService indicatorService,
                           IndicatorParameterService indicatorParameterService,
                           UserManagementService userManagementService) {
        this.brokerService = brokerService;
        this.instrumentService = instrumentService;
        this.instrumentPairService = instrumentPairService;
        this.timeframeService = timeframeService;
        this.indicatorService = indicatorService;
        this.indicatorParameterService = indicatorParameterService;
        this.userManagementService = userManagementService;
    }

    @GetMapping
    public String admin(Model model) {
        model.addAttribute("brokers", brokerService.list());
        model.addAttribute("instruments", instrumentService.list());
        model.addAttribute("instrumentPairs", instrumentPairService.list());
        model.addAttribute("timeframes", timeframeService.list());
        model.addAttribute("indicators", indicatorService.list());
        model.addAttribute("indicatorParameters", indicatorParameterService.list());
        model.addAttribute("brokerCodes", BrokerCode.values());
        model.addAttribute("assetTypes", InstrumentAssetType.values());
        model.addAttribute("marketTypes", InstrumentMarketType.values());
        model.addAttribute("timeframeCodes", TimeframeCode.values());
        model.addAttribute("indicatorCodes", IndicatorCode.values());
        model.addAttribute("parameterTypes", IndicatorParameterDataType.values());
        model.addAttribute("users", userManagementService.listUsers());
        model.addAttribute("userRoles", PortalRole.values());
        return "admin";
    }

}
