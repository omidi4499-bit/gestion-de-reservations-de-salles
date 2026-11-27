package local.roomreserve.common;

import java.io.Serializable;

public final class Reponse implements Serializable {
    private static final long serialVersionUID = 1L;
    public int protocolVersion = 1;
    public boolean success;
    public String message;
    public String sessionToken;
    public UserDto user;
    public RoomDto[] rooms;
    public ReservationDto[] reservations;
    public int createdId;

    public Reponse() {}
    public static Reponse ok(String message) {
        Reponse response = new Reponse();
        response.success = true;
        response.message = message;
        return response;
    }
    public static Reponse error(String message) {
        Reponse response = new Reponse();
        response.message = message;
        return response;
    }
}
