import os
L = ['package ocforge.core;', '', 'import com.google.gson.stream.JsonReader;', 'import com.google.gson.stream.JsonWriter;', 'import org.apache.logging.log4j.Logger;', '',
     '/** Generated: calls that the log4j and gson of 1.8.9 Forge do not have. */', 'public final class LogX {']
for lv in ('trace', 'debug', 'info', 'warn', 'error', 'fatal'):
    for n in range(1, 11):
        ps = ', '.join('Object a%d' % i for i in range(n)); xs = ', '.join('a%d' % i for i in range(n))
        L.append('    public static void %s(Logger l, String m, %s) { l.%s(m, new Object[] {%s}); }' % (lv, ps, lv, xs))
L += ['    public static String getPath(JsonReader r) { return "$"; }',
      '    public static JsonWriter value(JsonWriter w, Boolean b) throws java.io.IOException { return b == null ? w.nullValue() : w.value(b.booleanValue()); }', '}', '']
open(os.path.dirname(os.path.abspath(__file__)) + '/core/src/ocforge/core/LogX.java', 'w').write('\n'.join(L))
