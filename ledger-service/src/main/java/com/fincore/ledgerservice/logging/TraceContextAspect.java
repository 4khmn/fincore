package com.fincore.ledgerservice.logging;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class TraceContextAspect {

    @Around("@annotation(org.springframework.scheduling.annotation.Scheduled)")
    public Object aroundScheduled(ProceedingJoinPoint pjp) throws Throwable {
        TraceContext.ensureTraceId();
        TraceContext.ensureSpanId();
        try {
            return pjp.proceed();
        } finally {
            TraceContext.clear();
        }
    }
}
