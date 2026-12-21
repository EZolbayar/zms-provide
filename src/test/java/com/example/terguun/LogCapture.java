package com.example.terguun;

import java.io.StringWriter;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.WriterAppender;
import org.apache.logging.log4j.core.config.Configurator;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.layout.PatternLayout;

/**
 * Тестийн хугацаанд нэг logger-ийн бичсэн мессежийг цуглуулна. Ингэснээр log.txt-д юу орохыг
 * (жишээ нь нууц үг, токен ороогүйг) шалгаж болно. try-with-resources-ээр ашиглана.
 */
public final class LogCapture implements AutoCloseable {

    private final StringWriter out = new StringWriter();
    private final String loggerName;
    private final Level previousLevel;
    private final LoggerContext context;
    private final WriterAppender appender;

    public LogCapture(String loggerName, Level level) {
        this.loggerName = loggerName;
        this.context = (LoggerContext) LogManager.getContext(false);
        this.previousLevel = context.getLogger(loggerName).getLevel();
        Configurator.setLevel(loggerName, level);

        appender = WriterAppender.newBuilder()
                .setName("capture-" + loggerName)
                .setTarget(out)
                .setLayout(PatternLayout.newBuilder().withPattern("%m%n").build())
                .build();
        appender.start();
        LoggerConfig config = context.getConfiguration().getLoggerConfig(loggerName);
        config.addAppender(appender, null, null);
        context.updateLoggers();
    }

    public LogCapture(Class<?> type, Level level) {
        this(type.getName(), level);
    }

    public String text() {
        return out.toString();
    }

    @Override
    public void close() {
        context.getConfiguration().getLoggerConfig(loggerName).removeAppender(appender.getName());
        Configurator.setLevel(loggerName, previousLevel);
        appender.stop();
        context.updateLoggers();
    }
}
