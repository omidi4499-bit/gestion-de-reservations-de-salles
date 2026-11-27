package local.roomreserve.client;

import local.roomreserve.common.ReservationDto;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class ExportManager {
    private ExportManager() {}

    public static Path exportReservations(ReservationDto[] reservations) throws IOException {
        Path directory = Path.of(System.getProperty("user.home"), ".room-reservation", "exports");
        Files.createDirectories(directory);
        String stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));
        Path file = directory.resolve("reservations-" + stamp + ".csv");
        StringBuilder csv = new StringBuilder("id,room,date,start,end,status,reason\n");
        if (reservations != null) {
            for (ReservationDto r : reservations) {
                csv.append(r.id).append(',')
                        .append(quote(r.roomName)).append(',')
                        .append(quote(r.date)).append(',')
                        .append(quote(r.startTime)).append(',')
                        .append(quote(r.endTime)).append(',')
                        .append(quote(r.status)).append(',')
                        .append(quote(r.reason)).append('\n');
            }
        }
        Files.writeString(file, csv.toString(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        return file;
    }

    private static String quote(String text) {
        String value = text == null ? "" : text;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}
