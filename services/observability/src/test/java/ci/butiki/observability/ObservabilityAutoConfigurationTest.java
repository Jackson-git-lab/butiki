package ci.butiki.observability;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.LoggerContext;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.sdk.logs.export.LogRecordExporter;
import io.opentelemetry.sdk.testing.exporter.InMemoryLogRecordExporter;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class ObservabilityAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ObservabilityAutoConfiguration.class));

    @Test
    void wrapsLogExportersWithMasking() {
        runner.withBean(LogRecordExporter.class, InMemoryLogRecordExporter::create)
                .run(context -> assertThat(context.getBean(LogRecordExporter.class))
                        .isInstanceOf(MaskingLogRecordExporter.class));
    }

    @Test
    void sendsLogbackLogsToOpenTelemetryOnce() {
        runner.withBean(OpenTelemetry.class, OpenTelemetry::noop)
                .run(first -> runner.withBean(OpenTelemetry.class, OpenTelemetry::noop)
                        .run(second -> {
                            LoggerContext logback = (LoggerContext) LoggerFactory.getILoggerFactory();
                            var root = logback.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
                            assertThat(root.getAppender(ObservabilityAutoConfiguration.APPENDER_NAME))
                                    .isNotNull();
                            assertThat(root.iteratorForAppenders())
                                    .toIterable()
                                    .filteredOn(a -> ObservabilityAutoConfiguration.APPENDER_NAME.equals(a.getName()))
                                    .hasSize(1);
                        }));
    }

    @Test
    void doesNothingWithoutOpenTelemetry() {
        runner.run(context -> assertThat(context).doesNotHaveBean("openTelemetryAppenderInstaller"));
    }
}
