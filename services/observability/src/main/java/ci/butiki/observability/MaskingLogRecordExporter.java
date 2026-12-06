package ci.butiki.observability;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.AttributeType;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.common.AttributesBuilder;
import io.opentelemetry.api.common.Value;
import io.opentelemetry.api.common.ValueType;
import io.opentelemetry.api.logs.Severity;
import io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.common.InstrumentationScopeInfo;
import io.opentelemetry.sdk.logs.data.LogRecordData;
import io.opentelemetry.sdk.logs.export.LogRecordExporter;
import io.opentelemetry.sdk.resources.Resource;
import java.util.Collection;

/**
 * Masque les journaux envoyés en OpenTelemetry (vers Loki) avant qu'ils quittent le service.
 *
 * <p>Le SDK ne permet pas de réécrire un journal une fois émis : on intercale donc ce décorateur devant l'exportateur,
 * qui transmet une copie masquée du texte et des attributs textuels (message et pile d'une exception compris).
 */
public class MaskingLogRecordExporter implements LogRecordExporter {

    private final LogRecordExporter delegate;

    public MaskingLogRecordExporter(LogRecordExporter delegate) {
        this.delegate = delegate;
    }

    @Override
    public CompletableResultCode export(Collection<LogRecordData> logs) {
        return delegate.export(
                logs.stream().<LogRecordData>map(MaskedLogRecord::new).toList());
    }

    @Override
    public CompletableResultCode flush() {
        return delegate.flush();
    }

    @Override
    public CompletableResultCode shutdown() {
        return delegate.shutdown();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static Attributes mask(Attributes attributes) {
        AttributesBuilder builder = Attributes.builder();
        attributes.forEach((key, value) -> {
            if (key.getType() == AttributeType.STRING) {
                builder.put((AttributeKey<String>) key, Masking.mask((String) value));
            } else {
                builder.put((AttributeKey) key, value);
            }
        });
        return builder.build();
    }

    private record MaskedLogRecord(LogRecordData original, Value<?> body, Attributes attributes)
            implements LogRecordData {

        MaskedLogRecord(LogRecordData original) {
            this(original, maskBody(original.getBodyValue()), mask(original.getAttributes()));
        }

        private static Value<?> maskBody(Value<?> body) {
            return body != null && body.getType() == ValueType.STRING
                    ? Value.of(Masking.mask((String) body.getValue()))
                    : body;
        }

        @Override
        public Value<?> getBodyValue() {
            return body;
        }

        @Override
        @SuppressWarnings("deprecation")
        public io.opentelemetry.sdk.logs.data.Body getBody() {
            return body == null
                    ? io.opentelemetry.sdk.logs.data.Body.empty()
                    : io.opentelemetry.sdk.logs.data.Body.string(body.asString());
        }

        @Override
        public Attributes getAttributes() {
            return attributes;
        }

        @Override
        public Resource getResource() {
            return original.getResource();
        }

        @Override
        public InstrumentationScopeInfo getInstrumentationScopeInfo() {
            return original.getInstrumentationScopeInfo();
        }

        @Override
        public long getTimestampEpochNanos() {
            return original.getTimestampEpochNanos();
        }

        @Override
        public long getObservedTimestampEpochNanos() {
            return original.getObservedTimestampEpochNanos();
        }

        @Override
        public SpanContext getSpanContext() {
            return original.getSpanContext();
        }

        @Override
        public Severity getSeverity() {
            return original.getSeverity();
        }

        @Override
        public String getSeverityText() {
            return original.getSeverityText();
        }

        @Override
        public int getTotalAttributeCount() {
            return original.getTotalAttributeCount();
        }

        @Override
        public String getEventName() {
            return original.getEventName();
        }
    }
}
