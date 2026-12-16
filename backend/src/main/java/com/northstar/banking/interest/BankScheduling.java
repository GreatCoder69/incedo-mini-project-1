package com.northstar.banking.interest;

import com.northstar.banking.common.BankCalendar;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class BankScheduling {
    @Bean Clock bankClock() { return Clock.system(BankCalendar.ZONE); }
}
