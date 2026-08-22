/*
 * The MIT License
 *
 * Copyright (c) 2004-2010, Sun Microsystems, Inc.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package hudson.console;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;

import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class ConsoleAnnotationOutputStreamTest {

    /**
     * A truncated/corrupt annotation preamble followed by a non-ASCII byte forces
     * {@link ConsoleNote#readFrom} to fail, which makes {@link ConsoleAnnotationOutputStream}
     * log the offending bytes decoded using the stream's own charset (not the JVM default
     * charset), so that the logged text matches what was actually written to the console.
     */
    @Test
    void eolWritesPlainTextUsingProvidedCharset() throws Exception {
        // non-printable/non-ASCII characters are rendered as \\uXXXX by SourceCodeEscapers
        assertThat(decodeCorruptAnnotationUsing(StandardCharsets.ISO_8859_1), containsString("\\u00E9"));
        assertThat(decodeCorruptAnnotationUsing(StandardCharsets.UTF_8), containsString("\\uFFFD"));
    }

    @Test
    void eolPassesThroughPlainTextUnchanged() throws Exception {
        StringWriter sw = new StringWriter();
        try (ConsoleAnnotationOutputStream<Object> out =
                new ConsoleAnnotationOutputStream<>(sw, null, new Object(), StandardCharsets.UTF_8)) {
            out.write("hello world\n".getBytes(StandardCharsets.UTF_8));
        }
        assertThat(sw.toString(), is("hello world\n"));
    }

    private String decodeCorruptAnnotationUsing(Charset charset) throws IOException {
        byte[] preamble = ConsoleNote.PREAMBLE;
        byte[] line = new byte[preamble.length + 1];
        System.arraycopy(preamble, 0, line, 0, preamble.length);
        line[preamble.length] = (byte) 0xE9; // invalid base64 char; also charset-sensitive
        StringWriter sw = new StringWriter();
        Logger logger = Logger.getLogger(ConsoleAnnotationOutputStream.class.getName());
        AtomicReference<String> captured = new AtomicReference<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                captured.set(record.getMessage());
            }

            @Override
            public void flush() { }

            @Override
            public void close() throws SecurityException { }
        };
        Level originalLevel = logger.getLevel();
        logger.setLevel(Level.FINE);
        logger.addHandler(handler);
        try {
            try (ConsoleAnnotationOutputStream<Object> out =
                    new ConsoleAnnotationOutputStream<>(sw, null, new Object(), charset)) {
                out.write(line);
                out.write('\n');
            }
        } finally {
            logger.removeHandler(handler);
            logger.setLevel(originalLevel);
        }
        return captured.get();
    }
}
