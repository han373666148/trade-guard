package com.tradeguard.job;

import com.tradeguard.service.ReconcileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReconcileJob {

    private final ReconcileService reconcileService;

    @Scheduled(fixedDelay = 600_000)
    public void reconcileToday(){
        reconcileService.reconcile(LocalDate.now());
    }

    @Scheduled(cron = "0 10 0 * * ?")
    public void reconcileYesterday(){
        reconcileService.reconcile(LocalDate.now().minusDays(1));
    }

}
