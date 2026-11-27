package local.roomreserve.common;

import java.io.Serializable;

public final class Request implements Serializable {
    private static final long serialVersionUID = 1L;
    public int protocolVersion = 1;
    public String operation;
    public String username;
    public String password;
    public String sessionToken;
    public int userId;
    public int id;
    public RoomDto room;
    public ReservationDto reservation;

    public Request() {}
    public Request(String operation) { this.operation = operation; }
}
