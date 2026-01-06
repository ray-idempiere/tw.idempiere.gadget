package tw.topgiga.dashboard.view;

import java.util.List;
import java.util.ArrayList;

import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.select.SelectorComposer;
import org.zkoss.zk.ui.select.annotation.Listen;
import org.zkoss.zk.ui.select.annotation.Wire;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Button;
import org.zkoss.zul.Label;

import tw.topgiga.dashboard.model.ExchangeRateService;
import tw.topgiga.dashboard.model.ExchangeRateService.RatePoint;

public class ExchangeRateGadget extends SelectorComposer<Component> {
    private static final long serialVersionUID = 1L;

    @Wire
    private Button refreshBtn;

    @Wire
    private Label statusLabel;

    @Override
    public void doAfterCompose(Component comp) throws Exception {
        super.doAfterCompose(comp);
        loadDataAndDraw();
    }

    @Listen("onClick = #refreshBtn")
    public void onRefresh() {
        loadDataAndDraw();
    }

    @Listen("onChartResize = #chartDivExchange")
    public void onChartResize() {
        loadDataAndDraw();
    }

    private void loadDataAndDraw() {
        try {
            ExchangeRateService service = new ExchangeRateService();
            List<RatePoint> rates = service.getDailyRates();

            if (rates.isEmpty()) {
                if (statusLabel != null)
                    statusLabel.setValue("No data available.");
                return;
            }

            // Filter for past 1 year
            java.time.LocalDate oneYearAgo = java.time.LocalDate.now().minusYears(1);
            String cutOffDate = java.time.format.DateTimeFormatter.BASIC_ISO_DATE.format(oneYearAgo);

            List<RatePoint> filteredRates = new ArrayList<>();
            RatePoint lastPoint = null;

            for (RatePoint p : rates) {
                if (p.date.compareTo(cutOffDate) >= 0) {
                    filteredRates.add(p);
                    if (lastPoint == null || p.date.compareTo(lastPoint.date) > 0) {
                        lastPoint = p;
                    }
                }
            }

            if (filteredRates.isEmpty() && !rates.isEmpty()) {
                filteredRates = rates.subList(Math.max(0, rates.size() - 365), rates.size());
                if (!filteredRates.isEmpty())
                    lastPoint = filteredRates.get(filteredRates.size() - 1);
            }

            StringBuilder json = new StringBuilder();
            json.append("[['Date', 'USD/TWD']");

            for (RatePoint p : filteredRates) {
                String d = p.date;
                if (d.length() == 8) {
                    d = d.substring(0, 4) + "-" + d.substring(4, 6) + "-" + d.substring(6, 8);
                }
                json.append(",['").append(d).append("',").append(p.rate).append("]");
            }
            json.append("]");

            // Call the global Javascript function defined in the HTML block
            // Note: ZK's evalJavaScript executes in the global context usually, or we
            // prefix with window.
            // window.updateExchangeRateChart(...)
            String cmd = "if(window.updateExchangeRateChart) { updateExchangeRateChart(" + json.toString()
                    + "); } else { console.error('updateExchangeRateChart not defined'); }";
            Clients.evalJavaScript(cmd);

            if (lastPoint != null) {
                if (statusLabel != null) {
                    String d = lastPoint.date;
                    if (d.length() == 8) {
                        d = d.substring(0, 4) + "-" + d.substring(4, 6) + "-" + d.substring(6, 8);
                    }
                    statusLabel.setValue("Last Updated: " + d + " | Rate: " + lastPoint.rate);
                    statusLabel.setStyle("font-weight: bold; font-size: 14px; margin: 10px;");
                }
            } else {
                if (statusLabel != null)
                    statusLabel.setValue("Data loaded: " + filteredRates.size() + " records (1 Year).");
            }

        } catch (Exception e) {
            e.printStackTrace();
            if (statusLabel != null)
                statusLabel.setValue("Error: " + e.getMessage());
        }
    }
}
