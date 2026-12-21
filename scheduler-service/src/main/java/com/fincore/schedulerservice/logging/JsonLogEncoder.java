package com.fincore.schedulerservice.logging;

import net.logstash.logback.encoder.LogstashEncoder;

public class JsonLogEncoder extends LogstashEncoder {

    public void setTraceIdField(String key) {
        addIncludeMdcKeyName(key);
    }

    public void setSpanIdField(String key) {
        addIncludeMdcKeyName(key);
    }
}
