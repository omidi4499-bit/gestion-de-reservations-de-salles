package local.roomreserve.client;

import local.roomreserve.common.ReservationDto;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

public final class ReservationArchive {
    private static final long MAX_ARCHIVE_BYTES = 5_000_000;
    private static final int MAX_RESERVATIONS = 10_000;

    private ReservationArchive() {}

    public static void save(Path file, ReservationDto[] reservations) throws IOException {
        if (reservations == null || reservations.length > MAX_RESERVATIONS) {
            throw new IllegalArgumentException("The reservation list is invalid or too large.");
        }
        for (ReservationDto reservation : reservations) {
            if (reservation == null) throw new IllegalArgumentException("The reservation list contains an empty entry.");
        }
        try (ObjectOutputStream output = new ObjectOutputStream(new BufferedOutputStream(
                Files.newOutputStream(file, StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)))) {
            output.writeObject(reservations.clone());
        }
    }

    public static ReservationDto[] load(Path file) throws IOException {
        long size = Files.size(file);
        if (size > MAX_ARCHIVE_BYTES) throw new IOException("The reservation archive is too large.");
        try (ObjectInputStream input = new ObjectInputStream(
                new BufferedInputStream(Files.newInputStream(file)))) {
            input.setObjectInputFilter(ReservationArchive::filterInput);
            Object value = input.readObject();
            if (!(value instanceof ReservationDto[] reservations) || reservations.length > MAX_RESERVATIONS) {
                throw new IOException("The file is not a valid reservation archive.");
            }
            for (ReservationDto reservation : reservations) {
                if (reservation == null) throw new IOException("The archive contains an empty reservation.");
            }
            return reservations;
        } catch (ClassNotFoundException ex) {
            throw new IOException("The reservation archive could not be read.", ex);
        }
    }

    private static ObjectInputFilter.Status filterInput(ObjectInputFilter.FilterInfo info) {
        if (info.depth() > 5 || info.references() > MAX_RESERVATIONS * 12L ||
                info.streamBytes() > MAX_ARCHIVE_BYTES) {
            return ObjectInputFilter.Status.REJECTED;
        }
        Class<?> type = info.serialClass();
        if (type == null) return ObjectInputFilter.Status.UNDECIDED;
        while (type.isArray()) type = type.getComponentType();
        if (type == ReservationDto.class || type == String.class) return ObjectInputFilter.Status.ALLOWED;
        return ObjectInputFilter.Status.REJECTED;
    }
}
