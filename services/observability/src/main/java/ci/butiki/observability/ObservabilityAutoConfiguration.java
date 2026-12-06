package ci.butiki.observability;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import io.opentelemetry.sdk.logs.export.LogRecordExporter;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;

/** Branche les journaux sur OpenTelemetry et garantit qu'ils sont masqués avant export. */
@AutoConfiguration(afterName = "org.springframework.boot.opentelemetry.autoconfigure.OpenTelemetrySdkAutoConfiguration")
public class ObservabilityAutoConfiguration {

    static final String APPENDER_NAME = "OPENTELEMETRY";

    static final String CORRELATION_FIELD = "X-Correlation-Id";

    /** Tout exportateur de journaux, celui d'OTLP compris, passe par le masquage. */
    @Bean
    static BeanPostProcessor maskingLogRecordExporterPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                return bean instanceof LogRecordExporter exporter && !(bean instanceof MaskingLogRecordExporter)
                        ? new MaskingLogRecordExporter(exporter)
                        : bean;
            }
        };
    }

    /**
     * Ajoute à Logback un appender qui transmet chaque journal au SDK OpenTelemetry (avec l'identifiant de trace), en
     * plus de la sortie standard en JSON.
     */
    @Bean
    @ConditionalOnBean(OpenTelemetry.class)
    @ConditionalOnClass(LoggerContext.class)
    SmartInitializingSingleton openTelemetryAppenderInstaller(OpenTelemetry openTelemetry) {
        return () -> {
            if (!(LoggerFactory.getILoggerFactory() instanceof LoggerContext context)) {
                return;
            }
            Logger root = context.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
            // Un seul appender, même si plusieurs contextes Spring démarrent dans la même JVM (tests).
            root.detachAppender(APPENDER_NAME);
            OpenTelemetryAppender appender = new OpenTelemetryAppender();
            appender.setName(APPENDER_NAME);
            appender.setContext(context);
            // Le contexte de trace est déjà transmis à part ; du MDC, seul l'identifiant de corrélation est utile.
            appender.setCaptureMdcAttributes(CORRELATION_FIELD);
            appender.setOpenTelemetry(openTelemetry);
            appender.start();
            root.addAppender(appender);
        };
    }
}
