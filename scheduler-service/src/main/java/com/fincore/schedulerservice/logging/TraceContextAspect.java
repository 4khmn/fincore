package com.fincore.schedulerservice.logging;

import org.apache.kafka.clients.consumer.ConsumerRecord;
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

    @Around("@annotation(org.springframework.kafka.annotation.KafkaListener)")
    public Object aroundKafkaListener(ProceedingJoinPoint pjp) throws Throwable {
        ConsumerRecord<?, ?> record = findConsumerRecord(pjp.getArgs());
        if (record != null) {
            KafkaTraceUtils.fromKafkaHeaders(record.headers());
        }
        TraceContext.ensureTraceId();
        TraceContext.ensureSpanId();
        try {
            return pjp.proceed();
        } finally {
            TraceContext.clear();
        }
    }

    @SuppressWarnings("unchecked")
    private ConsumerRecord<?, ?> findConsumerRecord(Object[] args) {
        if (args == null) {
            return null;
        }
        for (Object arg : args) {
            if (arg instanceof ConsumerRecord) {
                return (ConsumerRecord<?, ?>) arg;
            }
        }
        return null;
    }
}
