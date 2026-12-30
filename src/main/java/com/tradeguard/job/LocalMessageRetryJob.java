package com.tradeguard.job;

import com.tradeguard.entity.LocalMessage;
import com.tradeguard.mq.TradeEventPublisher;
import com.tradeguard.service.LocalMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class LocalMessageRetryJob {

    private static final int BATCH_SIZE = 50;
    private final LocalMessageService localMessageService;
    private final TradeEventPublisher tradeEventPublisher;

    @Scheduled(fixedDelay = 5000)
    public void retryPendingMessages() {
        List<LocalMessage> dueMessages=localMessageService.listDueMessages(BATCH_SIZE);
        if (dueMessages.isEmpty()){
            return;
        }
        for (LocalMessage msg : dueMessages) {
            if(!localMessageService.claimForRetry(msg.getId())){
                continue;
            }
            boolean sent=tradeEventPublisher.sendNow(msg);
            if(!sent){
                localMessageService.handleRetryFailure(msg);
            }
        }
    }

}
