package local.roomreserve.logging;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

public final class AuditLogger {
    private static final Path LOG_FILE = Path.of("logs.txt");
    private static final String HEADER = "timestamp | user | operation | result\n";

    private AuditLogger() {}

    public static synchronized void record(String user, String operation, String result) throws IOException {
        try (FileChannel channel = FileChannel.open(LOG_FILE,
                StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
            try (FileLock lock = channel.lock()) {
                channel.position(channel.size());
                if (channel.size() == 0) write(channel, HEADER);
                String timestamp = OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
                write(channel, timestamp + " | " + field(user) + " | " + field(operation) +
                        " | " + field(result) + "\n");
                channel.force(false);
            }
        }
    }

    private static void write(FileChannel channel, String value) throws IOException {
        ByteBuffer bytes = StandardCharsets.UTF_8.encode(value);
        while (bytes.hasRemaining()) channel.write(bytes);
    }

    private static String field(String value) {
        if (value == null || value.isBlank()) return "-";
        return value.replace('\r', ' ').replace('\n', ' ').replace('|', '/');
    }
}
