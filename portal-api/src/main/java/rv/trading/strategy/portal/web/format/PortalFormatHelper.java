package rv.trading.strategy.portal.web.format;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

@Component("fmt")
public class PortalFormatHelper {

    private static final String EM_DASH = "—";
    private static final int PNL_SCALE = 4;
    private static final DateTimeFormatter TIMESTAMP_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneOffset.UTC);

    public String qty(BigDecimal value) {
        return plainNumber(value);
    }

    public String price(BigDecimal value) {
        return plainNumber(value);
    }

    public String pnl(BigDecimal value) {
        if (value == null || value.signum() == 0) {
            return "0";
        }
        return value.setScale(PNL_SCALE, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    public String timestamp(Instant value) {
        if (value == null) {
            return EM_DASH;
        }
        return TIMESTAMP_FORMATTER.format(value);
    }

    private static String plainNumber(BigDecimal value) {
        if (value == null) {
            return EM_DASH;
        }
        return value.stripTrailingZeros().toPlainString();
    }
}
