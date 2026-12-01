package ocforge.slf4j;

import java.util.concurrent.ConcurrentHashMap;
import org.apache.logging.log4j.LogManager;
import org.slf4j.ILoggerFactory;
import org.slf4j.IMarkerFactory;
import org.slf4j.Logger;
import org.slf4j.Marker;
import org.slf4j.event.Level;
import org.slf4j.helpers.BasicMarkerFactory;
import org.slf4j.helpers.LegacyAbstractLogger;
import org.slf4j.helpers.MessageFormatter;
import org.slf4j.helpers.NOPMDCAdapter;
import org.slf4j.spi.MDCAdapter;
import org.slf4j.spi.SLF4JServiceProvider;

/** slf4j on top of the log4j that 1.8.9 Forge has. */
public class Provider implements SLF4JServiceProvider {
    private final ConcurrentHashMap<String, Logger> all = new ConcurrentHashMap<>();
    private final IMarkerFactory markers = new BasicMarkerFactory();
    private final MDCAdapter mdc = new NOPMDCAdapter();

    public ILoggerFactory getLoggerFactory() { return n -> all.computeIfAbsent(n, L::new); }
    public IMarkerFactory getMarkerFactory() { return markers; }
    public MDCAdapter getMDCAdapter() { return mdc; }
    public String getRequestedApiVersion() { return "2.0.99"; }
    public void initialize() {}

    static final class L extends LegacyAbstractLogger {
        private final transient org.apache.logging.log4j.Logger to;
        L(String n) { this.name = n; this.to = LogManager.getLogger(n); }
        public boolean isTraceEnabled() { return to.isTraceEnabled(); }
        public boolean isDebugEnabled() { return to.isDebugEnabled(); }
        public boolean isInfoEnabled() { return to.isInfoEnabled(); }
        public boolean isWarnEnabled() { return to.isWarnEnabled(); }
        public boolean isErrorEnabled() { return to.isErrorEnabled(); }
        protected String getFullyQualifiedCallerName() { return null; }
        protected void handleNormalizedLoggingCall(Level level, Marker marker, String pattern, Object[] args, Throwable t) {
            String m = MessageFormatter.basicArrayFormat(pattern, args);
            switch (level) {
                case TRACE: to.trace(m, t); break;
                case DEBUG: to.debug(m, t); break;
                case INFO: to.info(m, t); break;
                case WARN: to.warn(m, t); break;
                default: to.error(m, t);
            }
        }
    }
}
