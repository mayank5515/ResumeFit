package com.resumefit.market;

import com.resumefit.market.MarketDtos.CreateMarketReportRequest;
import com.resumefit.market.MarketDtos.MarketReportDetail;
import com.resumefit.market.MarketDtos.MarketReportSummary;
import com.resumefit.security.CurrentUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Market view: no AI call (it reuses the already-parsed JDs), so it isn't rate limited. */
@RestController
@RequestMapping("/api/market-reports")
@RequiredArgsConstructor
public class MarketController {

    private final MarketService marketService;
    private final CurrentUser currentUser;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public MarketReportDetail create(@Valid @RequestBody CreateMarketReportRequest request) {
        return marketService.create(currentUser.id(), request);
    }

    @GetMapping
    public List<MarketReportSummary> list() {
        return marketService.list(currentUser.id());
    }

    @GetMapping("/{id}")
    public MarketReportDetail get(@PathVariable Long id) {
        return marketService.get(currentUser.id(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        marketService.delete(currentUser.id(), id);
    }
}
