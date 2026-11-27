package local.roomreserve.common;

import java.io.Serializable;

public final class ReservationDto implements Serializable {
    private static final long serialVersionUID = 1L;
    public int id;
    public int userId;
    public int roomId;
    public String date;
    public String startTime;
    public String endTime;
    public String reason;
    public String status;
    public String userName;
    public String roomName;

    public ReservationDto() {}
}
