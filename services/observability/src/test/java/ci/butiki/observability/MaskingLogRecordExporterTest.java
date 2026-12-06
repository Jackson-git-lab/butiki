package ci.butiki.observability;

import static org.assertj.core.api.Assertions.assertThat;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.logs.Severity;
import io.opentelemetry.sdk.logs.data.LogRecordData;
import io.opentelemetry.sdk.testing.exporter.InMemoryLogRecordExporter;
import io.opentelemetry.sdk.testing.logs.TestLogRecordData;
import java.util.List;
import org.junit.jupiter.api.Test;

class MaskingLogRecordExporterTest {

    private final InMemoryLogRecordExporter received = InMemoryLogRecordExporter.create();
    private final MaskingLogRecordExporter exporter = new MaskingLogRecordExporter(received);

    @Test
    void masksBodyAndTextAttributesBeforeExport() {
        LogRecordData log = TestLogRecordData.builder()
                .setBody("Code envoyé au 07 12 34 56 78")
                .setSeverity(Severity.INFO)
                .setAttributes(Attributes.of(
                        AttributeKey.stringKey("exception.message"),
                        "token=s3cr3t!",
                        AttributeKey.longKey("order"),
                        1049L))
                .build();

        exporter.export(List.of(log));

        LogRecordData sent = received.getFinishedLogRecordItems().getFirst();
        assertThat(sent.getBodyValue().asString()).isEqualTo("Code envoyé au ***78");
        assertThat(sent.getBody().asString()).isEqualTo("Code envoyé au ***78");
        assertThat(sent.getAttributes().get(AttributeKey.stringKey("exception.message")))
                .isEqualTo("token=***");
        assertThat(sent.getAttributes().get(AttributeKey.longKey("order"))).isEqualTo(1049L);
        assertThat(sent.getSeverity()).isEqualTo(Severity.INFO);
        assertThat(sent.getSpanContext()).isEqualTo(log.getSpanContext());
        assertThat(sent.getTimestampEpochNanos()).isEqualTo(log.getTimestampEpochNanos());
    }

    @Test
    void keepsLogsWithoutBody() {
        exporter.export(List.of(TestLogRecordData.builder().build()));

        assertThat(received.getFinishedLogRecordItems()).hasSize(1);
    }

    @Test
    void delegatesFlushAndShutdown() {
        assertThat(exporter.flush().isSuccess()).isTrue();
        assertThat(exporter.shutdown().isSuccess()).isTrue();
    }
}
