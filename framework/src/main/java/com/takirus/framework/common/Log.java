package com.takirus.framework.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.android.LogcatAppender;
import ch.qos.logback.classic.encoder.PatternLayoutEncoder;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.rolling.FixedWindowRollingPolicy;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.SizeBasedTriggeringPolicy;
import ch.qos.logback.core.util.FileSize;
import com.takirus.framework.interfaces.ILogger;

public class Log implements ILogger {

    private static ch.qos.logback.classic.Logger root;
    private static ILogger instance = new Log();

    private final Logger log = LoggerFactory.getLogger("takirus");

    private Log() { }

    public static ILogger Instance() { return instance; }

    public static void Configure(String level, String logDir) {
        Log inst = (Log) instance;
        inst.configureInner(level, logDir);
    }

    private void configureInner(String level, String logDir) {
        try {
            LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
            context.reset();

            RollingFileAppender<ILoggingEvent> rolling = new RollingFileAppender<>();
            rolling.setAppend(true);
            rolling.setContext(context);
            rolling.setFile(logDir + "/takirus.log");

            SizeBasedTriggeringPolicy<ILoggingEvent> trg = new SizeBasedTriggeringPolicy<>();
            trg.setMaxFileSize(new FileSize(3 * 1024 * 1024));
            trg.setContext(context);
            trg.start();

            FixedWindowRollingPolicy policy = new FixedWindowRollingPolicy();
            policy.setFileNamePattern(logDir + "/takirus.log.%i");
            policy.setMaxIndex(9);
            policy.setMinIndex(1);
            policy.setParent(rolling);
            policy.setContext(context);
            policy.start();

            rolling.setRollingPolicy(policy);
            rolling.setTriggeringPolicy(trg);

            PatternLayoutEncoder enc = new PatternLayoutEncoder();
            enc.setPattern("%d{yyyy.MM.dd HH:mm:ss.SSS} [%thread] [%-5level] %logger{36} - %msg%n");
            enc.setContext(context);
            enc.start();
            rolling.setEncoder(enc);
            rolling.start();

            PatternLayoutEncoder enc2 = new PatternLayoutEncoder();
            enc2.setContext(context);
            enc2.setPattern("[%thread] %msg%n");
            enc2.start();

            LogcatAppender logcat = new LogcatAppender();
            logcat.setContext(context);
            logcat.setEncoder(enc2);
            logcat.start();

            root = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
            root.setLevel(Level.toLevel(level));
            root.addAppender(rolling);
            root.addAppender(logcat);
            android.util.Log.i("takirus", "logback configured, file=" + logDir + "/takirus.log");
        } catch (Exception e) {
            android.util.Log.e("takirus", "logback configure failed: " + e, e);
        }
    }

    public static void setLogLevel(String level) {
        if (root != null) root.setLevel(Level.toLevel(level));
    }

    @Override public void error(String msg) { log.error(msg); }
    @Override public void error(String f, Object... a) { log.error(f, a); }
    @Override public void error(Throwable ex) { log.error("", ex); }
    @Override public void debug(String msg) { log.debug(msg); }
    @Override public void debug(String f, Object... a) { log.debug(f, a); }
    @Override public void info(String msg) { log.info(msg); }
    @Override public void info(String f, Object... a) { log.info(f, a); }
    @Override public void trace(String msg) { log.trace(msg); }
    @Override public void trace(String f, Object... a) { log.trace(f, a); }
    @Override public void warn(String msg) { log.warn(msg); }
    @Override public void warn(String f, Object... a) { log.warn(f, a); }
}

